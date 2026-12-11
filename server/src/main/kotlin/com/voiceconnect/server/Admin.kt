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

@Serializable data class AdminStats(val users: Long, val active: Long, val onlineNow: Long, val openReports: Long, val pendingSelfies: Long, val callsToday: Long, val chipsSoldToday: Long)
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
    )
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
