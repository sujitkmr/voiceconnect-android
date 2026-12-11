package com.voiceconnect.core

import com.voiceconnect.core.safety.ContentScreen
import com.voiceconnect.core.safety.ContentScreen.Issue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContentScreenTest {
    private val screen = ContentScreen()

    @Test fun `clean bio passes`() =
        assertEquals(emptyList<Issue>(), screen.screen("I love music, travel and long chats about books."))

    @Test fun `phone numbers are blocked even when spaced`() {
        assertTrue(Issue.PHONE_NUMBER in screen.screen("call me 98765 43210"))
        assertTrue(Issue.PHONE_NUMBER in screen.screen("+91-9876543210"))
    }

    @Test fun `email and upi handles are told apart`() {
        assertTrue(Issue.EMAIL in screen.screen("mail priya@example.com"))
        assertTrue(Issue.PAYMENT_HANDLE in screen.screen("pay me at priya@okaxis"))
    }

    @Test fun `links and social handles`() {
        assertTrue(Issue.LINK in screen.screen("see www.mysite.in"))
        assertTrue(Issue.SOCIAL_HANDLE in screen.screen("message on WhatsApp"))
    }

    @Test fun `solicitation terms are blocked by word not substring`() {
        assertTrue(Issue.BLOCKED_TERM in screen.screen("looking for a sugar daddy"))
        assertTrue(Issue.BLOCKED_TERM in screen.screen("Nudes available"))
        // "Sussex" contains "sex" but is a place name
        assertEquals(emptyList<Issue>(), screen.screen("I studied in Sussex"))
    }
}
