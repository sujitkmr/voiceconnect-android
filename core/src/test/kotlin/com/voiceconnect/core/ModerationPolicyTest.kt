package com.voiceconnect.core

import com.voiceconnect.core.safety.ModerationAction
import com.voiceconnect.core.safety.ModerationPolicy
import com.voiceconnect.core.safety.Report
import com.voiceconnect.core.safety.ReportReason
import org.junit.Assert.assertEquals
import org.junit.Test

class ModerationPolicyTest {
    private val policy = ModerationPolicy()
    private val now = 10L * 24 * 3600 * 1000

    private fun r(reporter: String, reason: ReportReason, ageMs: Long = 0) = Report(reporter, "u1", reason, now - ageMs)

    @Test fun `single low report is queued`() =
        assertEquals(ModerationAction.QUEUE_REVIEW, policy.actionFor(listOf(r("a", ReportReason.OTHER)), now))

    @Test fun `underage report escalates immediately`() =
        assertEquals(ModerationAction.ESCALATE_URGENT, policy.actionFor(listOf(r("a", ReportReason.UNDERAGE)), now))

    @Test fun `two high severity reporters hide the profile`() = assertEquals(
        ModerationAction.HIDE_PENDING_REVIEW,
        policy.actionFor(listOf(r("a", ReportReason.SEXUAL_CONTENT), r("b", ReportReason.SOLICITATION)), now),
    )

    @Test fun `same reporter repeating does not count twice`() = assertEquals(
        ModerationAction.QUEUE_REVIEW,
        policy.actionFor(List(5) { r("a", ReportReason.HARASSMENT) }, now),
    )

    @Test fun `three unique reporters hide the profile`() = assertEquals(
        ModerationAction.HIDE_PENDING_REVIEW,
        policy.actionFor(listOf("a", "b", "c").map { r(it, ReportReason.SPAM_SCAM) }, now),
    )

    @Test fun `old reports fall out of the window`() = assertEquals(
        ModerationAction.QUEUE_REVIEW,
        policy.actionFor(listOf("a", "b", "c").map { r(it, ReportReason.SPAM_SCAM, ageMs = 2L * 24 * 3600 * 1000) }, now),
    )
}
