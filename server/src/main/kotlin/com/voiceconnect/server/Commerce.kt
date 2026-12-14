package com.voiceconnect.server

import com.voiceconnect.core.model.AccountStatus
import com.voiceconnect.core.model.CallDirection
import com.voiceconnect.core.model.CallOutcome
import com.voiceconnect.core.model.CallPermission
import com.voiceconnect.core.model.CallRecord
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

fun Services.startCall(user: Services.User, peerId: String): CallTicket = db.tx {
    if (user.status != AccountStatus.ACTIVE) forbidden("Your account can't make calls right now.")
    if (peerId == user.id) bad()
    if (user.gender != com.voiceconnect.core.model.Gender.MALE) forbidden("Only speakers can place calls. Listeners receive calls.")
    val peer = userById(peerId)?.takeIf { it.status == AccountStatus.ACTIVE && !it.hidden } ?: notFound("This profile is no longer available.")
    if (blockedEitherWay(user.id, peerId)) notFound("This profile is no longer available.")
    if (peer.gender != com.voiceconnect.core.model.Gender.FEMALE) forbidden("You can only call listeners.")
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
    CallTicket(id, peerId, peer.rate, balance, config.graceSeconds, rtc.token(id, 1), rtc.appIdOrEmpty, id, 1)
}

fun Services.incomingCalls(user: Services.User): List<IncomingCall> = db.tx {
    query(
        """SELECT c.id, c.caller_id, c.created_ms, u.display_name, u.avatar_id, u.city FROM calls c JOIN users u ON u.id = c.caller_id
           WHERE c.callee_id = ? AND c.status = 'RINGING' AND c.created_ms > ? ORDER BY c.created_ms DESC""",
        user.id, clock() - RING_TIMEOUT_MS,
    ) { IncomingCall(it.getString(1), it.getString(2), it.getString(4), avatarUrl(it.getString(5)), it.getString(6), it.getLong(3)) }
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
            credit(c.caller, "call:${c.id}", -charge, "CALL_CHARGE", null, c.id, "Call with ${peer?.displayName ?: "a user"}")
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
