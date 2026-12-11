package com.voiceconnect.core.safety

/**
 * First-line screen for user-written text (display name and About Me) before it is sent for review.
 * It blocks contact details, which are used to move users off-platform, and solicitation terms.
 * The server runs the same checks plus human review; this is not the only line of moderation.
 */
class ContentScreen(
    private val blockedTerms: Set<String> = DEFAULT_BLOCKED_TERMS,
) {
    enum class Issue(val message: String) {
        PHONE_NUMBER("Please don't share phone numbers"),
        EMAIL("Please don't share email addresses"),
        LINK("Links aren't allowed"),
        PAYMENT_HANDLE("Please don't share UPI IDs or payment details"),
        SOCIAL_HANDLE("Please don't share social media handles"),
        BLOCKED_TERM("This text breaks our Community Guidelines"),
    }

    fun screen(text: String): List<Issue> {
        if (text.isBlank()) return emptyList()
        val issues = linkedSetOf<Issue>()
        val lower = text.lowercase()
        val digitsOnly = text.filter { it.isDigit() }
        if (PHONE.containsMatchIn(text) || digitsOnly.length >= 10) issues += Issue.PHONE_NUMBER
        if (EMAIL.containsMatchIn(text)) issues += Issue.EMAIL
        else if (UPI.containsMatchIn(text)) issues += Issue.PAYMENT_HANDLE
        if (LINK.containsMatchIn(lower)) issues += Issue.LINK
        if (SOCIAL.containsMatchIn(lower)) issues += Issue.SOCIAL_HANDLE
        val words = lower.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.toSet()
        if (blockedTerms.any { term -> if (' ' in term) lower.contains(term) else term in words }) {
            issues += Issue.BLOCKED_TERM
        }
        return issues.toList()
    }

    companion object {
        private val PHONE = Regex("(\\+?91[\\s-]?)?[6-9](\\s?-?\\d){9}")
        private val EMAIL = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
        private val UPI = Regex("[A-Za-z0-9._-]{2,}@[A-Za-z]{2,}")
        private val LINK = Regex("(https?://|www\\.|\\.com\\b|\\.in\\b|t\\.me/|wa\\.me/)")
        private val SOCIAL = Regex("\\b(whatsapp|telegram|insta(gram)?|snap(chat)?|ig id|dm me)\\b")

        /** Starter list; the production list lives on the server and is reviewed by the trust and safety team. */
        val DEFAULT_BLOCKED_TERMS = setOf(
            "sex", "sexy", "nude", "nudes", "escort", "hookup", "sugar daddy", "sugar baby",
            "paid date", "video sex", "adult chat", "girlfriend experience", "one night",
        )
    }
}
