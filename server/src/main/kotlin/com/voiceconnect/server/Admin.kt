package com.voiceconnect.server

import kotlinx.serialization.Serializable

@Serializable
data class AdminUser(
    val id: String, val name: String, val displayName: String, val mobileMasked: String, val city: String, val dob: String,
    val status: String, val hidden: Boolean, val selfieStatus: String, val idStatus: String, val rate: Int, val balance: Int,
    val bio: String, val avatarUrl: String?, val selfieId: String?, val idDocId: String?, val openReports: Int, val createdAtEpochMs: Long,
)

@Serializable
data class AdminReport(
    val id: String, val reporterName: String, val reportedId: String, val reportedName: String, val reason: String,
    val note: String, val status: String, val createdAtEpochMs: Long,
)

@Serializable data class AdminStats(
    val users: Long, val active: Long, val onlineNow: Long, val openReports: Long, val pendingSelfies: Long, val callsToday: Long, val chipsSoldToday: Long,
    val funnel: AdminFunnel = AdminFunnel(), val openCallIssues: Long = 0, val payoutsRequested: Long = 0, val payoutsRequestedPaise: Long = 0,
    val earningsOwedPaise: Long = 0, val revenuePaise30d: Long = 0, val listenersLive: Long = 0,
)

/** Where people drop off, all time: sign-up -> finished profile -> first call -> first recharge -> second recharge. */
@Serializable data class AdminFunnel(
    val signedUp: Long = 0, val finishedSignUp: Long = 0, val callers: Long = 0, val listeners: Long = 0,
    val callersWithCall: Long = 0, val callersWithPurchase: Long = 0, val callersRepeatPurchase: Long = 0,
    val listenersVerified: Long = 0, val listenersWithCall: Long = 0,
)

@Serializable data class AdminPayout(
    val id: String, val userId: String, val name: String, val legalName: String, val upiId: String, val pan: String,
    val amountPaise: Long, val status: String, val reference: String, val createdAtEpochMs: Long,
)

@Serializable data class AdminCallIssue(
    val callId: String, val callerId: String, val callerName: String, val listenerName: String, val problem: String, val note: String,
    val rating: Int?, val connectedSeconds: Int, val chipsCharged: Int, val status: String, val createdAtEpochMs: Long,
)
@Serializable data class AdminAction(val action: String, val value: Int? = null, val note: String? = null)

fun Services.adminStats() = db.tx {
    val now = clock()
    AdminStats(
        users = long("SELECT COUNT(*) FROM users"),
        active = long("SELECT COUNT(*) FROM users WHERE status = 'ACTIVE'"),
        onlineNow = long("SELECT COUNT(*) FROM users WHERE last_seen_ms > ?", now - Services.ONLINE_WINDOW_MS),
        openReports = long("SELECT COUNT(*) FROM reports WHERE status = 'OPEN'"),
        pendingSelfies = long("SELECT COUNT(*) FROM users WHERE selfie_status = 'PENDING' OR id_status = 'PENDING'"),
        callsToday = long("SELECT COUNT(*) FROM calls WHERE created_ms > ?", now - Services.DAY),
        chipsSoldToday = long("SELECT COALESCE(SUM(delta), 0) FROM ledger WHERE type = 'PURCHASE' AND created_ms > ?", now - Services.DAY),
        funnel = AdminFunnel(
            signedUp = long("SELECT COUNT(*) FROM users"),
            finishedSignUp = long("SELECT COUNT(*) FROM users WHERE status <> 'ONBOARDING'"),
            callers = long("SELECT COUNT(*) FROM users WHERE role = 'CALLER' AND status <> 'ONBOARDING'"),
            listeners = long("SELECT COUNT(*) FROM users WHERE role = 'LISTENER' AND status <> 'ONBOARDING'"),
            callersWithCall = long("SELECT COUNT(DISTINCT caller_id) FROM calls WHERE connected_ms IS NOT NULL"),
            callersWithPurchase = long("SELECT COUNT(DISTINCT user_id) FROM ledger WHERE type = 'PURCHASE'"),
            callersRepeatPurchase = long("SELECT COUNT(*) FROM (SELECT user_id FROM ledger WHERE type = 'PURCHASE' GROUP BY user_id HAVING COUNT(*) >= 2) t"),
            listenersVerified = long("SELECT COUNT(*) FROM users WHERE role = 'LISTENER' AND selfie_status = 'VERIFIED'"),
            listenersWithCall = long("SELECT COUNT(DISTINCT callee_id) FROM calls WHERE connected_ms IS NOT NULL"),
        ),
        openCallIssues = long("SELECT COUNT(*) FROM call_feedback WHERE status = 'OPEN'"),
        payoutsRequested = long("SELECT COUNT(*) FROM payouts WHERE status = 'REQUESTED'"),
        payoutsRequestedPaise = long("SELECT COALESCE(SUM(amount_paise), 0) FROM payouts WHERE status = 'REQUESTED'"),
        earningsOwedPaise = long("SELECT COALESCE(SUM(amount_paise), 0) FROM earnings"),
        revenuePaise30d = long("SELECT COALESCE(SUM(amount_paise), 0) FROM ledger WHERE type = 'PURCHASE' AND created_ms > ?", now - 30 * Services.DAY),
        listenersLive = long(
            "SELECT COUNT(*) FROM users WHERE role = 'LISTENER' AND status = 'ACTIVE' AND hidden = FALSE AND available_for_calls = TRUE AND last_seen_ms > ?",
            now - Services.ONLINE_WINDOW_MS,
        ),
    )
}

fun Services.adminPayouts(status: String): List<AdminPayout> = db.tx {
    query(
        "SELECT p.*, u.display_name FROM payouts p LEFT JOIN users u ON u.id = p.user_id WHERE p.status = ? ORDER BY p.created_ms LIMIT 200", status,
    ) {
        AdminPayout(
            it.getString("id"), it.getString("user_id"), it.getString("display_name") ?: "Deleted", it.getString("legal_name"), it.getString("upi_id"),
            it.getString("pan"), it.getLong("amount_paise"), it.getString("status"), it.getString("reference"), it.getLong("created_ms"),
        )
    }
}

/** paid: money sent by UPI, [reference] is the UTR. returned: not paid; the amount goes back to the listener's balance. */
fun Services.adminPayoutAction(id: String, action: String, reference: String?) = db.tx {
    data class P(val user: String, val amount: Long, val status: String, val upi: String)
    val p = one("SELECT user_id, amount_paise, status, upi_id FROM payouts WHERE id = ?", id) { P(it.getString(1), it.getLong(2), it.getString(3), it.getString(4)) }
        ?: notFound()
    if (p.status != "REQUESTED") bad("This withdrawal is already ${p.status.lowercase()}.")
    when (action) {
        "paid" -> {
            val utr = reference?.trim()?.takeIf { it.length in 6..40 } ?: bad("Enter the UPI reference (UTR)")
            exec("UPDATE payouts SET status = 'PAID', reference = ?, updated_ms = ? WHERE id = ?", utr, clock(), id)
            notify(p.user, "Withdrawal paid", "${com.voiceconnect.core.domain.Payouts.rupees(p.amount)} was sent to ${p.upi}. Reference: $utr.")
        }
        "returned" -> {
            exec("UPDATE payouts SET status = 'RETURNED', reference = ?, updated_ms = ? WHERE id = ?", reference?.take(100).orEmpty(), clock(), id)
            earn(clock(), p.user, "payout-return:$id", p.amount, com.voiceconnect.core.model.EarningType.PAYOUT_RETURNED, id, "Withdrawal returned to balance")
            notify(p.user, "Withdrawal not sent", "We couldn't send your withdrawal${reference?.let { ": $it" } ?: ""}. The amount is back in your earnings. Check your UPI ID and try again.")
        }
        else -> bad("Unknown action")
    }
    audit("payout_$action", p.user, "$id ${reference.orEmpty()}")
}

fun Services.adminCallIssues(status: String): List<AdminCallIssue> = db.tx {
    query(
        """SELECT f.*, c.connected_seconds, c.charged, a.display_name AS caller, b.display_name AS listener FROM call_feedback f
           JOIN calls c ON c.id = f.call_id LEFT JOIN users a ON a.id = f.caller_id LEFT JOIN users b ON b.id = f.callee_id
           WHERE f.status = ? ORDER BY f.created_ms LIMIT 200""",
        status,
    ) {
        AdminCallIssue(
            it.getString("call_id"), it.getString("caller_id"), it.getString("caller") ?: "Deleted", it.getString("listener") ?: "Deleted",
            it.getString("problem").orEmpty(), it.getString("note"), it.getInt("rating").takeIf { _ -> !it.wasNull() },
            it.getInt("connected_seconds"), it.getInt("charged"), it.getString("status"), it.getLong("created_ms"),
        )
    }
}

/** refund: gives the caller back what the call cost and takes the matching amount from the listener's earnings. close: no refund. */
fun Services.adminCallIssueAction(callId: String, action: String) = db.tx {
    data class F(val caller: String, val callee: String, val status: String)
    val f = one("SELECT caller_id, callee_id, status FROM call_feedback WHERE call_id = ?", callId) { F(it.getString(1), it.getString(2), it.getString(3)) }
        ?: notFound()
    if (f.status != "OPEN") bad("This report is already closed.")
    when (action) {
        "refund" -> {
            val charged = one("SELECT charged FROM calls WHERE id = ?", callId) { it.getInt(1) } ?: 0
            if (charged > 0 && credit(f.caller, "refund:$callId", charged, "REFUND", null, callId, "Refund for a call problem")) {
                val earned = one("SELECT amount_paise FROM earnings WHERE idem_key = ?", "earn:$callId") { it.getLong(1) } ?: 0
                if (earned > 0) earn(clock(), f.callee, "earn-reversal:$callId", -earned, com.voiceconnect.core.model.EarningType.CALL_REFUND_REVERSAL, callId, "Call refunded to the caller")
            }
            exec("UPDATE call_feedback SET status = 'REFUNDED' WHERE call_id = ?", callId)
            notify(f.caller, "Call refunded", "We checked your report and returned $charged chips to your wallet.")
        }
        "close" -> {
            exec("UPDATE call_feedback SET status = 'CLOSED' WHERE call_id = ?", callId)
            notify(f.caller, "Call report reviewed", "We checked your report about this call. It didn't qualify for a refund. Reply to support if you need more help.")
        }
        else -> bad("Unknown action")
    }
    audit("call_issue_$action", callId, null)
}

/** filter: all | review (pending verification or under review) | reported | suspended */
fun Services.adminUsers(filter: String, q: String?): List<AdminUser> = db.tx {
    val where = when (filter) {
        "review" -> "(u.status = 'UNDER_REVIEW' OR u.selfie_status = 'PENDING' OR u.id_status = 'PENDING')"
        "reported" -> "EXISTS (SELECT 1 FROM reports r WHERE r.reported_id = u.id AND r.status = 'OPEN')"
        "suspended" -> "(u.status = 'SUSPENDED' OR u.hidden = TRUE)"
        else -> "1 = 1"
    }
    val term = q?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
    val sql = "SELECT u.id FROM users u WHERE $where" +
        (if (term != null) " AND (LOWER(u.full_name) LIKE ? OR u.mobile LIKE ? OR u.id = ?)" else "") +
        " ORDER BY u.created_ms DESC LIMIT 200"
    val args = if (term != null) arrayOf<Any?>("%$term%", "%$term%", term) else emptyArray()
    query(sql, *args) { it.getString(1) }.mapNotNull { id ->
        val u = userById(id) ?: return@mapNotNull null
        AdminUser(
            id = u.id, name = u.fullName, displayName = u.displayName,
            mobileMasked = u.mobile?.let { com.voiceconnect.core.domain.Validators.maskMobile(it) } ?: "",
            city = u.city, dob = u.dob, status = u.status.name, hidden = u.hidden, selfieStatus = u.selfieStatus.name,
            idStatus = u.idStatus.name, rate = u.rate, balance = balance(u.id), bio = u.bio, avatarUrl = avatarUrl(u.avatarId),
            selfieId = one("SELECT id FROM media WHERE owner_id = ? AND kind = 'selfie'", u.id) { it.getString(1) },
            idDocId = one("SELECT id FROM media WHERE owner_id = ? AND kind = 'id'", u.id) { it.getString(1) },
            openReports = long("SELECT COUNT(*) FROM reports WHERE reported_id = ? AND status = 'OPEN'", u.id).toInt(),
            createdAtEpochMs = one("SELECT created_ms FROM users WHERE id = ?", u.id) { it.getLong(1) } ?: 0,
        )
    }
}

fun Services.adminAct(userId: String, a: AdminAction) = db.tx {
    val u = userById(userId) ?: notFound()
    when (a.action) {
        "approve" -> {
            exec("UPDATE users SET status = 'ACTIVE', hidden = FALSE WHERE id = ?", u.id)
            notify(u.id, "Profile approved", "Your profile passed review. You can now make and receive calls.")
        }
        "suspend" -> {
            exec("UPDATE users SET status = 'SUSPENDED', hidden = TRUE WHERE id = ?", u.id)
            exec("DELETE FROM sessions WHERE user_id = ?", u.id)
        }
        "unsuspend" -> exec("UPDATE users SET status = 'ACTIVE', hidden = FALSE WHERE id = ?", u.id)
        "hide" -> exec("UPDATE users SET hidden = TRUE WHERE id = ?", u.id)
        "unhide" -> exec("UPDATE users SET hidden = FALSE WHERE id = ?", u.id)
        "verify_selfie", "reject_selfie", "verify_id", "reject_id" -> {
            val col = if (a.action.endsWith("selfie")) "selfie_status" else "id_status"
            val ok = a.action.startsWith("verify")
            exec("UPDATE users SET $col = ? WHERE id = ?", if (ok) "VERIFIED" else "REJECTED", u.id)
            val what = if (col == "selfie_status") "selfie" else "ID"
            notify(
                u.id, if (ok) "You're verified" else "Verification not accepted",
                if (ok) "Your $what was approved. The Verified badge now shows on your profile." else "Your $what couldn't be accepted. Open your profile to try again with a clearer photo.",
            )
        }
        "rate" -> exec("UPDATE users SET rate_per_minute = ? WHERE id = ?", (a.value ?: bad()).coerceIn(0, 100), u.id)
        "grant_chips" -> {
            val chips = (a.value ?: bad()).coerceIn(-10_000, 10_000)
            credit(u.id, "admin:${Crypto.id()}", chips, "ADJUSTMENT", null, "admin", a.note?.take(100) ?: "Adjustment by support")
            notify(u.id, "Wallet updated", if (chips >= 0) "$chips chips were added by our support team." else "${-chips} chips were removed by our support team.")
        }
        "delete" -> deleteUserData(u.id)
        else -> bad("Unknown action")
    }
    audit("admin_${a.action}", u.id, listOfNotNull(a.value?.toString(), a.note).joinToString(" "))
}

fun Services.adminReports(status: String): List<AdminReport> = db.tx {
    query(
        """SELECT r.*, a.display_name AS reporter, b.display_name AS reported FROM reports r
           LEFT JOIN users a ON a.id = r.reporter_id LEFT JOIN users b ON b.id = r.reported_id
           WHERE r.status = ? ORDER BY r.created_ms DESC LIMIT 200""",
        status,
    ) {
        AdminReport(
            it.getString("id"), it.getString("reporter") ?: "Deleted", it.getString("reported_id"), it.getString("reported") ?: "Deleted",
            it.getString("reason"), it.getString("note"), it.getString("status"), it.getLong("created_ms"),
        )
    }
}

fun Services.adminResolveReport(id: String) = db.tx {
    exec("UPDATE reports SET status = 'RESOLVED' WHERE id = ?", id)
    audit("report_resolved", id, null)
}

private val adminHtml: String by lazy {
    Services::class.java.getResourceAsStream("/admin/admin.html")!!.readBytes().toString(Charsets.UTF_8)
}

/** The moderation panel at /admin. It holds no data itself; every call needs the admin token. */
fun adminPage(): String = adminHtml
