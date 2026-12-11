package com.voiceconnect.core.safety

/** Reasons offered in the in-app report sheet. Severity decides how fast a report is acted on. */
enum class ReportReason(val label: String, val severity: Severity) {
    SEXUAL_CONTENT("Sexual or explicit talk", Severity.HIGH),
    SOLICITATION("Asked for money or paid services", Severity.HIGH),
    UNDERAGE("May be under 18", Severity.CRITICAL),
    THREAT("Threats or violence", Severity.CRITICAL),
    HARASSMENT("Harassment or bullying", Severity.MEDIUM),
    HATE("Hate speech", Severity.HIGH),
    FAKE_PROFILE("Fake profile or impersonation", Severity.MEDIUM),
    SPAM_SCAM("Spam or scam", Severity.MEDIUM),
    OFF_PLATFORM("Asked to move to another app", Severity.LOW),
    OTHER("Something else", Severity.LOW);

    enum class Severity { LOW, MEDIUM, HIGH, CRITICAL }
}

data class Report(
    val reporterId: String,
    val reportedId: String,
    val reason: ReportReason,
    val createdAtEpochMs: Long,
)

enum class ModerationAction {
    /** Queue for human review within the normal SLA. */
    QUEUE_REVIEW,
    /** Hide from discovery and block new calls until a moderator decides. */
    HIDE_PENDING_REVIEW,
    /** Hide immediately and page the on-call moderator. */
    ESCALATE_URGENT,
}

/**
 * Decides the automatic first action for a reported user. Every path ends in human review;
 * automation only limits exposure while the review is pending.
 */
class ModerationPolicy(
    private val windowMs: Long = 24 * 60 * 60 * 1000L,
    private val hideAfterUniqueReporters: Int = 3,
) {
    fun actionFor(reports: List<Report>, nowEpochMs: Long): ModerationAction {
        val recent = reports.filter { nowEpochMs - it.createdAtEpochMs <= windowMs }
        if (recent.any { it.reason.severity == ReportReason.Severity.CRITICAL }) return ModerationAction.ESCALATE_URGENT
        val uniqueReporters = recent.map { it.reporterId }.toSet().size
        val highReporters = recent.filter { it.reason.severity == ReportReason.Severity.HIGH }
            .map { it.reporterId }.toSet().size
        return when {
            highReporters >= 2 -> ModerationAction.HIDE_PENDING_REVIEW
            uniqueReporters >= hideAfterUniqueReporters -> ModerationAction.HIDE_PENDING_REVIEW
            else -> ModerationAction.QUEUE_REVIEW
        }
    }

    /** Target time to first human review, shown in the reviewer notes and the Safety centre. */
    fun reviewSlaHours(reason: ReportReason): Int = when (reason.severity) {
        ReportReason.Severity.CRITICAL -> 1
        ReportReason.Severity.HIGH -> 12
        ReportReason.Severity.MEDIUM -> 24
        ReportReason.Severity.LOW -> 48
    }
}
