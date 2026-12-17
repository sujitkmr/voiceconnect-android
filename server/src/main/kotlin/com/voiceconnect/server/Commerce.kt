package com.voiceconnect.server

import com.voiceconnect.core.model.AccountStatus
import com.voiceconnect.core.model.CallDirection
import com.voiceconnect.core.model.CallOutcome
import com.voiceconnect.core.model.CallPermission
import com.voiceconnect.core.model.CallRecord
import com.voiceconnect.core.model.CallProblem
import com.voiceconnect.core.model.EarningEntry
import com.voiceconnect.core.model.EarningType
import com.voiceconnect.core.model.EarningsSummary
import com.voiceconnect.core.model.PayoutDetails
import com.voiceconnect.core.domain.Payouts
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.model.TransactionStatus
import com.voiceconnect.core.model.TransactionType
import com.voiceconnect.core.model.VerificationStatus
import com.voiceconnect.core.model.WalletTransaction
import com.voiceconnect.core.payment.CallMeter
import com.voiceconnect.core.payment.ChipCatalog
import com.voiceconnect.core.safety.ModerationAction
import com.voiceconnect.core.safety.ModerationPolicy
import com.voiceconnect.core.safety.Report
import com.voiceconnect.core.safety.ReportReason

// ---------------------------------------------------------------- wallet

val CATALOG = ChipCatalog.DEFAULT

fun Services.wallet(user: Services.User) = db.tx { WalletDto(balance(user.id)) }

fun Services.catalog() = CatalogDto(
    CATALOG.packs.map { CatalogPackDto(it.productId, it.pricePaise, it.chips, it.mostPopular) },
    emptyList(),
    clock(),
)

/** Verifies with Google, then credits once per purchase token. Re-sending the same token is safe. */
fun Services.verifyPlayPurchase(user: Services.User, r: PlayPurchaseRequest): WalletDto {
    val offer = CATALOG.offers(emptyList(), clock()).firstOrNull { it.pack.productId == r.productId } ?: bad("Unknown product.")
    val v = play.verify(r.productId, r.purchaseToken)
    if (v.obfuscatedAccountId != null && v.obfuscatedAccountId != Crypto.sha256(user.id)) forbidden("This purchase belongs to another account.")
    return db.tx {
        val applied = credit(
            user.id, "play:${r.purchaseToken}", offer.totalChips, "PURCHASE", offer.pack.pricePaise,
            v.orderId ?: r.orderId ?: r.purchaseToken.take(24), "Bought ${offer.totalChips} chips",
        )
        if (applied) notify(user.id, "Chips added", "${offer.totalChips} chips were added to your wallet.")
        WalletDto(balance(user.id))
    }
}

fun Services.transactions(user: Services.User, cursor: String?, limit: Int): PageDto<WalletTransaction> = db.tx {
    val size = limit.coerceIn(1, 50)
    val offset = cursor?.toIntOrNull() ?: 0
    val rows = query("SELECT * FROM ledger WHERE user_id = ? ORDER BY created_ms DESC LIMIT ? OFFSET ?", user.id, size + 1, offset) {
        WalletTransaction(
            id = it.getString("id"), type = TransactionType.valueOf(it.getString("type")), chipsDelta = it.getInt("delta"),
            amountPaise = it.longOrNull("amount_paise"), status = TransactionStatus.valueOf(it.getString("status")),
            createdAtEpochMs = it.getLong("created_ms"), reference = it.getString("reference"), description = it.getString("description"),
        )
    }
    PageDto(rows.take(size), if (rows.size > size) (offset + size).toString() else null)
}

// ---------------------------------------------------------------- calls

private const val RING_TIMEOUT_MS = 45_000L
private const val HEARTBEAT_TIMEOUT_MS = 45_000L

private data class CallRow(
    val id: String, val caller: String, val callee: String, val rate: Int, val grace: Int, val status: String,
    val createdMs: Long, val connectedMs: Long?, val endedMs: Long?, val connectedSeconds: Int, val charged: Int, val endReason: String?,
)

private fun Tx.call(id: String) = one("SELECT * FROM calls WHERE id = ?", id) {
    CallRow(
        it.getString("id"), it.getString("caller_id"), it.getString("callee_id"), it.getInt("rate"), it.getInt("grace"),
        it.getString("status"), it.getLong("created_ms"), it.longOrNull("connected_ms"), it.longOrNull("ended_ms"),
        it.getInt("connected_seconds"), it.getInt("charged"), it.getString("end_reason"),
    )
}

fun Services.startCall(user: Services.User, peerId: String): CallTicket {
    var ring: Map<String, String> = emptyMap()
    var peerToken: String? = null
    val ticket = db.tx {
    if (user.status != AccountStatus.ACTIVE) forbidden("Your account can't make calls right now.")
    if (peerId == user.id) bad()
    if (!user.isCaller) forbidden("Only callers can place calls. Listeners receive calls.")
    val peer = userById(peerId)?.takeIf { it.status == AccountStatus.ACTIVE && !it.hidden } ?: notFound("This profile is no longer available.")
    if (blockedEitherWay(user.id, peerId)) notFound("This profile is no longer available.")
    if (!peer.isListener) forbidden("You can only call listeners.")
    if (config.requireListenerSelfie && peer.selfieStatus != VerificationStatus.VERIFIED) notFound("This profile is no longer available.")
    val unanswered = query(
        "SELECT end_reason FROM calls WHERE caller_id = ? AND callee_id = ? AND created_ms > ? ORDER BY created_ms DESC LIMIT ?",
        user.id, peerId, clock() - Services.HOUR, config.unansweredCallLimit,
    ) { it.getString(1) }
    if (unanswered.size >= config.unansweredCallLimit && unanswered.all { it in setOf("DECLINED", "MISSED", "CANCELLED") }) {
        throw ApiError(429, "${peer.displayName} hasn't picked up your last few calls. Please try again later.")
    }
    if (!peer.privacy.availableForCalls) forbidden("${peer.displayName} isn't taking calls right now.")
    val allowed = when (peer.privacy.whoCanCallMe) {
        CallPermission.EVERYONE -> true
        CallPermission.VERIFIED_USERS -> user.selfieStatus == VerificationStatus.VERIFIED || !config.requireVerifiedCallers
        CallPermission.FAVOURITES -> long("SELECT COUNT(*) FROM favourites WHERE user_id = ? AND peer_id = ?", peerId, user.id) > 0
        CallPermission.NOBODY -> false
    }
    if (!allowed) forbidden("${peer.displayName} only takes calls from ${peer.privacy.whoCanCallMe.label.lowercase()}.")
    if (clock() - peer.lastSeenMs > Services.ONLINE_WINDOW_MS) throw ApiError(409, "${peer.displayName} is offline right now. Try again later.")
    val busy = long(
        "SELECT COUNT(*) FROM calls WHERE status IN ('RINGING', 'CONNECTED') AND (caller_id IN (?, ?) OR callee_id IN (?, ?))",
        user.id, peerId, user.id, peerId,
    )
    if (busy > 0) throw ApiError(409, "${peer.displayName} is on another call. Try again in a few minutes.")
    val balance = balance(user.id)
    val meter = CallMeter(peer.rate, config.graceSeconds)
    if (!meter.canStart(balance)) throw ApiError(402, "You need at least ${peer.rate} chips to start this call.")
    val id = Crypto.id()
    exec(
        "INSERT INTO calls(id, caller_id, callee_id, rate, grace, status, created_ms, caller_seen_ms) VALUES (?, ?, ?, ?, ?, 'RINGING', ?, ?)",
        id, user.id, peerId, peer.rate, config.graceSeconds, clock(), clock(),
    )
    peerToken = peer.pushToken
    ring = mapOf(
        "type" to "incoming_call", "callId" to id, "callerId" to user.id, "callerName" to user.displayName,
        "callerCity" to user.city, "callerAvatarUrl" to (avatarUrl(user.avatarId) ?: ""),
    )
    CallTicket(id, peerId, peer.rate, balance, config.graceSeconds, rtc.token(id, 1), rtc.appIdOrEmpty, id, 1)
    }
    // High priority so the listener's phone rings with the app closed; useless after the ring timeout.
    pushTo(peerToken, ring, (RING_TIMEOUT_MS / 1000).toInt(), true)
    return ticket
}

/** Tells the listener's phone to stop ringing (answered elsewhere, cancelled or missed). */
private fun Services.stopRinging(tx: Tx, callId: String, calleeId: String) {
    val token = tx.one("SELECT push_token FROM users WHERE id = ?", calleeId) { it.getString(1) }
    pushTo(token, mapOf("type" to "call_ended", "callId" to callId), 60, true)
}

fun Services.incomingCalls(user: Services.User): List<IncomingCall> = db.tx {
    query(
        """SELECT c.id, c.caller_id, c.created_ms, u.display_name, u.avatar_id, u.city FROM calls c JOIN users u ON u.id = c.caller_id
           WHERE c.callee_id = ? AND c.status = 'RINGING' AND c.created_ms > ? ORDER BY c.created_ms DESC""",
        user.id, clock() - RING_TIMEOUT_MS,
    ) { IncomingCall(it.getString(1), it.getString(2), it.getString(4), avatarUrl(it.getString(5)), it.getString(6), it.getLong(3)) }
        .map { it.copy(callerInfo = callerInfo(this, it.callerId, user.id)) }
}

/** What a listener sees before answering: verified, how new, and how many calls she's had with this caller. */
private fun Services.callerInfo(tx: Tx, callerId: String, listenerId: String): com.voiceconnect.core.model.CallerInfo = with(tx) {
    val caller = userById(callerId) ?: return com.voiceconnect.core.model.CallerInfo()
    com.voiceconnect.core.model.CallerInfo(
        isVerified = caller.selfieStatus == VerificationStatus.VERIFIED,
        memberSinceEpochMs = caller.createdMs,
        callsWithYou = long("SELECT COUNT(*) FROM calls WHERE caller_id = ? AND callee_id = ? AND connected_ms IS NOT NULL", callerId, listenerId).toInt(),
        isNewUser = clock() - caller.createdMs < 7 * Services.DAY,
    )
}

fun Services.acceptCall(user: Services.User, callId: String): CallTicket = db.tx {
    val c = call(callId)?.takeIf { it.callee == user.id } ?: notFound("This call has ended.")
    if (c.status != "RINGING" || clock() - c.createdMs > RING_TIMEOUT_MS) throw ApiError(409, "This call has ended.")
    exec("UPDATE calls SET status = 'CONNECTED', connected_ms = ?, callee_seen_ms = ? WHERE id = ?", clock(), clock(), callId)
    CallTicket(callId, c.caller, c.rate, 0, c.grace, rtc.token(callId, 2), rtc.appIdOrEmpty, callId, 2)
}

fun Services.declineCall(user: Services.User, callId: String) = db.tx {
    val c = call(callId)?.takeIf { it.callee == user.id } ?: notFound("This call has ended.")
    if (c.status == "RINGING") exec("UPDATE calls SET status = 'ENDED', ended_ms = ?, end_reason = 'DECLINED' WHERE id = ?", clock(), callId)
    stopRinging(this, callId, c.callee)
}

/** Both sides send this every 10 seconds; it returns the server's view so each side learns about the other. */
fun Services.heartbeat(user: Services.User, callId: String): CallStatusDto = db.tx {
    val c = call(callId)?.takeIf { it.caller == user.id || it.callee == user.id } ?: notFound()
    if (c.status == "RINGING" || c.status == "CONNECTED") {
        val col = if (c.caller == user.id) "caller_seen_ms" else "callee_seen_ms"
        exec("UPDATE calls SET $col = ? WHERE id = ?", clock(), callId)
    }
    status(c)
}

private fun Services.status(c: CallRow) = CallStatusDto(
    c.id, c.status,
    if (c.status == "CONNECTED" && c.connectedMs != null) ((clock() - c.connectedMs) / 1000).toInt() else c.connectedSeconds,
    c.endReason,
)

/**
 * Ends a call and settles the charge. Time is measured by the server (answer to hang-up), never taken
 * from the app, and capped at what the caller's balance covered.
 */
fun Services.endCall(user: Services.User, callId: String, reason: String = "HANGUP"): CallReceipt = db.tx {
    val c = call(callId)?.takeIf { it.caller == user.id || it.callee == user.id } ?: notFound("Call not found.")
    settleRow(this, c, reason)
    val done = call(callId)!!
    CallReceipt(callId, done.connectedSeconds, if (user.id == done.caller) done.charged else 0, balance(user.id))
}

/** Idempotent settlement. Must run inside a transaction. */
private fun Services.settleRow(tx: Tx, c: CallRow, reason: String) {
    with(tx) {
        if (c.status == "ENDED") return
        val now = clock()
        if (c.status == "RINGING") {
            val r = if (reason == "HANGUP") "CANCELLED" else reason
            exec("UPDATE calls SET status = 'ENDED', ended_ms = ?, end_reason = ? WHERE id = ?", now, r, c.id)
            stopRinging(this, c.id, c.callee)
            if (r == "CANCELLED" || r == "MISSED") {
                val caller = userById(c.caller)
                notify(c.callee, "Missed call", "You missed a call from ${caller?.displayName ?: "someone"}.")
            }
            return
        }
        val meter = CallMeter(c.rate, c.grace)
        val elapsed = ((now - (c.connectedMs ?: now)) / 1000).toInt().coerceAtLeast(0)
        val startBalance = balance(c.caller)
        val seconds = meter.maxConnectedSeconds(startBalance)?.let { elapsed.coerceAtMost(it) } ?: elapsed
        val charge = meter.chargeFor(seconds).coerceAtMost(startBalance.coerceAtLeast(0))
        exec(
            "UPDATE calls SET status = 'ENDED', ended_ms = ?, connected_seconds = ?, charged = ?, end_reason = ? WHERE id = ?",
            now, seconds, charge, reason, c.id,
        )
        if (charge > 0) {
            val peer = userById(c.callee)
            val caller = userById(c.caller)
            credit(c.caller, "call:${c.id}", -charge, "CALL_CHARGE", null, c.id, "Call with ${peer?.displayName ?: "a user"}")
            // The listener earns a fixed amount per chip spent, fixed when the call is settled.
            earn(
                now, c.callee, "earn:${c.id}", Payouts.earningPaise(charge, config.payoutPaisePerChip), EarningType.CALL_EARNING, c.id,
                "Call with ${caller?.displayName ?: "a caller"} · ${(seconds + 59) / 60} min",
            )
        }
    }
}

/** Background sweep: unanswered calls become missed, and calls whose apps went silent are ended and charged. */
fun Services.sweepCalls() = db.tx {
    val now = clock()
    val stale = query(
        """SELECT id FROM calls WHERE (status = 'RINGING' AND created_ms < ?)
           OR (status = 'CONNECTED' AND (caller_seen_ms < ? OR COALESCE(callee_seen_ms, 0) < ?))""",
        now - RING_TIMEOUT_MS, now - HEARTBEAT_TIMEOUT_MS, now - HEARTBEAT_TIMEOUT_MS,
    ) { it.getString(1) }
    stale.forEach { id -> call(id)?.let { settleRow(this, it, if (it.status == "RINGING") "MISSED" else "CONNECTION_LOST") } }
    // Also end connected calls whose caller has run out of chips.
    query("SELECT id FROM calls WHERE status = 'CONNECTED'") { it.getString(1) }.forEach { id ->
        val c = call(id) ?: return@forEach
        val max = CallMeter(c.rate, c.grace).maxConnectedSeconds(balance(c.caller)) ?: return@forEach
        if (c.connectedMs != null && (now - c.connectedMs) / 1000 >= max) settleRow(this, c, "ENDED_LOW_BALANCE")
    }
    // Finish deletions whose 30-day grace period has passed.
    query("SELECT id FROM users WHERE status = 'PENDING_DELETION' AND deletion_due_ms < ?", now) { it.getString(1) }.forEach { deleteUserData(it) }
    stale.size
}

fun Services.callStatus(user: Services.User, callId: String): CallStatusDto = db.tx {
    status(call(callId)?.takeIf { it.caller == user.id || it.callee == user.id } ?: notFound())
}

// ---------------------------------------------------------------- feedback

/** Caller's rating (1-5) and/or a problem report for a call. Sending again updates it. */
fun Services.callFeedback(user: Services.User, callId: String, r: CallFeedbackRequest) = db.tx {
    val c = call(callId)?.takeIf { it.caller == user.id || it.callee == user.id } ?: notFound("Call not found.")
    if (c.status != "ENDED") bad("You can rate a call once it has ended.")
    val rating = r.rating?.also { if (it !in 1..5) bad("Pick 1 to 5 stars") }
    if (rating != null && c.caller != user.id) forbidden("Only the caller rates a call.")
    if (rating != null && c.connectedMs == null) bad("This call didn't connect, so there's nothing to rate.")
    val problem = r.problem?.let { p -> CallProblem.entries.firstOrNull { it.name == p } ?: bad("Pick what went wrong") }
    insertIgnore(
        "INSERT INTO call_feedback(call_id, caller_id, callee_id, created_ms) VALUES (?, ?, ?, ?)", callId, c.caller, c.callee, clock(),
    )
    if (rating != null) exec("UPDATE call_feedback SET rating = ? WHERE call_id = ?", rating, callId)
    if (problem != null) {
        exec("UPDATE call_feedback SET problem = ?, note = ?, status = 'OPEN' WHERE call_id = ?", problem.name, r.note.take(500), callId)
        notify(user.id, "We got your report", "Thanks for telling us about this call. Our team will check it and reply within 2 days.")
    }
    Unit
}

// ---------------------------------------------------------------- earnings and payouts

fun Tx.earningsBalance(uid: String): Long = long("SELECT COALESCE(SUM(amount_paise), 0) FROM earnings WHERE user_id = ?", uid)

/** Idempotent per [idemKey], like the chip ledger. */
fun Tx.earn(now: Long, uid: String, idemKey: String, paise: Long, type: EarningType, reference: String, description: String): Boolean =
    insertIgnore(
        "INSERT INTO earnings(id, user_id, idem_key, amount_paise, type, reference, description, created_ms) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
        Crypto.id(), uid, idemKey, paise, type.name, reference.take(300), description.take(200), now,
    )

fun Services.earnings(user: Services.User): EarningsSummary = db.tx {
    if (!user.isListener) forbidden("Only listeners earn.")
    val u = userById(user.id)!!
    EarningsSummary(
        availablePaise = earningsBalance(u.id),
        lifetimePaise = long("SELECT COALESCE(SUM(amount_paise), 0) FROM earnings WHERE user_id = ? AND type IN ('CALL_EARNING', 'CALL_REFUND_REVERSAL')", u.id),
        pendingPayoutPaise = long("SELECT COALESCE(SUM(amount_paise), 0) FROM payouts WHERE user_id = ? AND status = 'REQUESTED'", u.id),
        paisePerChip = config.payoutPaisePerChip,
        minPayoutPaise = config.minPayoutPaise,
        payoutDetails = if (u.payoutUpi != null) PayoutDetails(u.payoutName.orEmpty(), u.payoutUpi, Payouts.maskPan(u.payoutPan.orEmpty())) else null,
        idVerified = u.idStatus == VerificationStatus.VERIFIED,
    )
}

fun Services.earningsHistory(user: Services.User, cursor: String?, limit: Int): PageDto<EarningEntry> = db.tx {
    if (!user.isListener) forbidden("Only listeners earn.")
    val size = limit.coerceIn(1, 50)
    val offset = cursor?.toIntOrNull() ?: 0
    val rows = query(
        """SELECT e.*, p.status AS pstatus, p.reference AS pref FROM earnings e LEFT JOIN payouts p ON e.type = 'PAYOUT' AND p.id = e.reference
           WHERE e.user_id = ? ORDER BY e.created_ms DESC, e.id LIMIT ? OFFSET ?""",
        user.id, size + 1, offset,
    ) {
        EarningEntry(
            it.getString("id"), EarningType.valueOf(it.getString("type")), it.getLong("amount_paise"), it.getLong("created_ms"),
            it.getString("description"), it.getString("pstatus").orEmpty(), it.getString("pref").orEmpty(),
        )
    }
    PageDto(rows.take(size), if (rows.size > size) (offset + size).toString() else null)
}

fun Services.savePayoutDetails(user: Services.User, r: PayoutDetailsRequest): EarningsSummary {
    db.tx {
        if (!user.isListener) forbidden("Only listeners earn.")
        com.voiceconnect.core.domain.Validators.nameError(r.legalName)?.let { bad("Enter the name on your bank account") }
        Payouts.upiError(r.upiId)?.let { bad(it) }
        Payouts.panError(r.pan)?.let { bad(it) }
        exec(
            "UPDATE users SET payout_name = ?, payout_upi = ?, payout_pan = ? WHERE id = ?",
            r.legalName.trim(), r.upiId.trim().lowercase(), Payouts.normalisePan(r.pan), user.id,
        )
        audit("payout_details_saved", user.id, null)
    }
    return earnings(user)
}

/** Moves the whole available balance into a payout request. An admin pays it by UPI and marks it paid. */
fun Services.requestPayout(user: Services.User): EarningsSummary {
    db.tx {
        if (!user.isListener) forbidden("Only listeners earn.")
        val u = userById(user.id)!!
        if (u.status != AccountStatus.ACTIVE) forbidden("Your account can't withdraw right now.")
        val available = earningsBalance(u.id)
        Payouts.requestError(available, config.minPayoutPaise, u.payoutUpi != null && u.payoutPan != null, u.idStatus == VerificationStatus.VERIFIED)
            ?.let { bad(it) }
        if (long("SELECT COUNT(*) FROM payouts WHERE user_id = ? AND status = 'REQUESTED'", u.id) > 0) {
            bad("You already have a withdrawal in progress. You can ask again once it's paid.")
        }
        val id = Crypto.id()
        exec(
            "INSERT INTO payouts(id, user_id, amount_paise, legal_name, upi_id, pan, status, created_ms, updated_ms) VALUES (?, ?, ?, ?, ?, ?, 'REQUESTED', ?, ?)",
            id, u.id, available, u.payoutName.orEmpty(), u.payoutUpi!!, u.payoutPan!!, clock(), clock(),
        )
        earn(clock(), u.id, "payout:$id", -available, EarningType.PAYOUT, id, "Withdrawal to ${u.payoutUpi}")
        notify(u.id, "Withdrawal requested", "${Payouts.rupees(available)} will reach ${u.payoutUpi} within 3 working days.")
        audit("payout_requested", u.id, available.toString())
    }
    return earnings(user)
}

// ---------------------------------------------------------------- Play refunds

/**
 * Takes back chips for purchases Google refunded or charged back, so nobody keeps talk time they got their money back for.
 * The balance can go below zero; the user then can't call until they recharge.
 */
fun Services.reverseVoidedPurchases(force: Boolean = false): Int {
    val now = clock()
    val last = db.tx { one("SELECT v FROM kv WHERE k = 'play_voided_checked_ms'") { it.getString(1).toLong() } } ?: (now - 30L * Services.DAY)
    if (!force && now - last < 30 * 60_000L) return 0
    val voided = play.voidedSince(last - 60 * 60_000L) // overlap an hour; reversals are idempotent
    var reversed = 0
    db.tx {
        voided.forEach { v ->
            val original = one("SELECT user_id, delta, reference FROM ledger WHERE idem_key = ?", "play:${v.purchaseToken}") {
                Triple(it.getString(1), it.getInt(2), it.getString(3))
            } ?: return@forEach
            val (uid, chips, ref) = original
            if (credit(uid, "void:${v.purchaseToken}", -chips, "REFUND", null, v.orderId ?: ref, "Purchase refunded by Google Play")) {
                reversed++
                notify(uid, "Purchase refunded", "Google Play refunded a purchase, so its $chips chips were removed from your wallet.")
                audit("play_voided", uid, v.orderId)
            }
        }
        if (one("SELECT v FROM kv WHERE k = 'play_voided_checked_ms'") { it.getString(1) } == null) {
            exec("INSERT INTO kv(k, v) VALUES ('play_voided_checked_ms', ?)", now.toString())
        } else exec("UPDATE kv SET v = ? WHERE k = 'play_voided_checked_ms'", now.toString())
    }
    return reversed
}

fun Services.history(user: Services.User, cursor: String?, limit: Int): PageDto<CallRecord> = db.tx {
    val size = limit.coerceIn(1, 50)
    val offset = cursor?.toIntOrNull() ?: 0
    val rows = query(
        "SELECT * FROM calls WHERE (caller_id = ? OR callee_id = ?) AND status = 'ENDED' ORDER BY created_ms DESC LIMIT ? OFFSET ?",
        user.id, user.id, size + 1, offset,
    ) {
        CallRow(
            it.getString("id"), it.getString("caller_id"), it.getString("callee_id"), it.getInt("rate"), it.getInt("grace"),
            it.getString("status"), it.getLong("created_ms"), it.longOrNull("connected_ms"), it.longOrNull("ended_ms"),
            it.getInt("connected_seconds"), it.getInt("charged"), it.getString("end_reason"),
        )
    }
    val items = rows.take(size).map { c ->
        val outgoing = c.caller == user.id
        val peer = userById(if (outgoing) c.callee else c.caller)
        CallRecord(
            id = c.id, peerId = peer?.id ?: "", peerName = peer?.displayName ?: "Deleted user", peerAvatarUrl = avatarUrl(peer?.avatarId),
            direction = if (outgoing) CallDirection.OUTGOING else CallDirection.INCOMING, startedAtEpochMs = c.connectedMs ?: c.createdMs,
            durationSeconds = c.connectedSeconds, chipsCharged = if (outgoing) c.charged else 0,
            outcome = when (c.endReason) {
                "DECLINED" -> CallOutcome.DECLINED
                "MISSED", "CANCELLED" -> CallOutcome.MISSED
                "ENDED_LOW_BALANCE" -> CallOutcome.ENDED_LOW_BALANCE
                "FAILED" -> CallOutcome.FAILED
                else -> if (c.connectedMs != null) CallOutcome.COMPLETED else CallOutcome.MISSED
            },
        )
    }
    PageDto(items, if (rows.size > size) (offset + size).toString() else null)
}

// ---------------------------------------------------------------- safety

private val moderation = ModerationPolicy()

fun Services.report(user: Services.User, r: ReportRequest) = db.tx {
    val reason = runCatching { ReportReason.valueOf(r.reason) }.getOrNull() ?: bad("Pick a reason")
    if (r.userId == user.id) bad()
    userById(r.userId) ?: notFound()
    exec(
        "INSERT INTO reports(id, reporter_id, reported_id, reason, note, call_id, created_ms) VALUES (?, ?, ?, ?, ?, ?, ?)",
        Crypto.id(), user.id, r.userId, reason.name, r.note.take(500), r.callId, clock(),
    )
    if (r.alsoBlock) insertIgnore("INSERT INTO blocks(user_id, peer_id, created_ms) VALUES (?, ?, ?)", user.id, r.userId, clock())
    val recent = query("SELECT reporter_id, reason, created_ms FROM reports WHERE reported_id = ? AND created_ms > ?", r.userId, clock() - Services.DAY) {
        Report(it.getString(1), r.userId, ReportReason.valueOf(it.getString(2)), it.getLong(3))
    }
    when (moderation.actionFor(recent, clock())) {
        ModerationAction.QUEUE_REVIEW -> Unit
        ModerationAction.HIDE_PENDING_REVIEW, ModerationAction.ESCALATE_URGENT -> {
            exec("UPDATE users SET hidden = TRUE WHERE id = ?", r.userId)
            audit("auto_hidden", r.userId, reason.name)
        }
    }
}

fun Services.myReports(user: Services.User): List<ReportSummary> = db.tx {
    query(
        "SELECT r.*, u.display_name FROM reports r LEFT JOIN users u ON u.id = r.reported_id WHERE r.reporter_id = ? ORDER BY r.created_ms DESC LIMIT 100",
        user.id,
    ) {
        ReportSummary(
            it.getString("id"), it.getString("display_name") ?: "Deleted user",
            runCatching { ReportReason.valueOf(it.getString("reason")).label }.getOrDefault("Other"),
            if (it.getString("status") == "OPEN") "Under review" else "Reviewed", it.getLong("created_ms"),
        )
    }
}

fun Services.block(user: Services.User, peerId: String) = db.tx {
    if (peerId == user.id) bad()
    insertIgnore("INSERT INTO blocks(user_id, peer_id, created_ms) VALUES (?, ?, ?)", user.id, peerId, clock())
    exec("DELETE FROM favourites WHERE (user_id = ? AND peer_id = ?) OR (user_id = ? AND peer_id = ?)", user.id, peerId, peerId, user.id)
    Unit
}

fun Services.unblock(user: Services.User, peerId: String) = db.tx { exec("DELETE FROM blocks WHERE user_id = ? AND peer_id = ?", user.id, peerId); Unit }

fun Services.blocked(user: Services.User): List<Profile> = db.tx {
    query("SELECT u.* FROM blocks b JOIN users u ON u.id = b.peer_id WHERE b.user_id = ? ORDER BY b.created_ms DESC", user.id) {
        it.getString("id")
    }.mapNotNull { userById(it)?.toPublic(clock(), false) }
}
