package com.voiceconnect.server

/**
 * Server settings, all read from environment variables so secrets never live in the repo.
 * See server/README.md for what each one does and which are required in production.
 */
data class Config(
    val port: Int = 8080,
    /** JDBC URL. Render gives `postgres://user:pass@host/db`, which [fromEnv] converts. Empty = in-memory H2 for local runs. */
    val databaseUrl: String = "",
    val databaseUser: String? = null,
    val databasePassword: String? = null,
    /** Accepts code 123456 for every number and skips real SMS. Testing only: must be false for real users. */
    val otpTestMode: Boolean = false,
    /** Phone number Google Play reviewers use; it always accepts [reviewerOtp]. */
    val reviewerMobile: String? = null,
    val reviewerOtp: String? = null,
    val msg91AuthKey: String? = null,
    val msg91TemplateId: String? = null,
    val firebaseProjectId: String? = null,
    val agoraAppId: String? = null,
    val agoraAppCertificate: String? = null,
    /** Google Play Developer API service-account JSON for verifying purchases. */
    val playServiceAccountJson: String? = null,
    val playPackageName: String = "com.voiceconnect.app",
    /** Credits Play purchases without asking Google. Testing only. */
    val playTestMode: Boolean = false,
    val adminToken: String? = null,
    val welcomeChips: Int = 10,
    val defaultRatePerMinute: Int = 2,
    val graceSeconds: Int = 10,
    /** New profiles go live straight away (text is still screened); false = an admin approves each one. */
    val autoApprove: Boolean = true,
    /** When true, "Verified users only" really requires a verified selfie. Off until selfie review is staffed. */
    val requireVerifiedCallers: Boolean = false,
    val publicBaseUrl: String = "",
    /** What a listener earns for each chip a caller spends with her, in paise (40 = ₹0.40). */
    val payoutPaisePerChip: Int = com.voiceconnect.core.domain.Payouts.DEFAULT_PAISE_PER_CHIP,
    val minPayoutPaise: Long = com.voiceconnect.core.domain.Payouts.DEFAULT_MIN_PAYOUT_PAISE,
    /** Listeners are shown to callers only after an admin approves their selfie. */
    val requireListenerSelfie: Boolean = true,
    /** Firebase service-account JSON (Cloud Messaging) so the server can ring a listener's phone when the app is closed. */
    val firebaseServiceAccountJson: String? = null,
    /** A caller whose last N calls to the same listener in an hour went unanswered can't ring her again until the hour passes. */
    val unansweredCallLimit: Int = 3,
) {
    val agoraEnabled get() = !agoraAppId.isNullOrBlank()

    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): Config {
            fun s(k: String) = env[k]?.takeIf { it.isNotBlank() }
            fun b(k: String) = s(k)?.lowercase() in setOf("1", "true", "yes")
            val (url, user, pass) = jdbc(s("DATABASE_URL"))
            return Config(
                port = s("PORT")?.toInt() ?: 8080,
                databaseUrl = url,
                databaseUser = user,
                databasePassword = pass,
                otpTestMode = b("OTP_TEST_MODE"),
                reviewerMobile = s("REVIEWER_MOBILE"),
                reviewerOtp = s("REVIEWER_OTP"),
                msg91AuthKey = s("MSG91_AUTH_KEY"),
                msg91TemplateId = s("MSG91_TEMPLATE_ID"),
                firebaseProjectId = s("FIREBASE_PROJECT_ID"),
                agoraAppId = s("AGORA_APP_ID"),
                agoraAppCertificate = s("AGORA_APP_CERTIFICATE"),
                playServiceAccountJson = s("PLAY_SERVICE_ACCOUNT_JSON"),
                playPackageName = s("PLAY_PACKAGE_NAME") ?: "com.voiceconnect.app",
                playTestMode = b("PLAY_TEST_MODE"),
                adminToken = s("ADMIN_TOKEN"),
                welcomeChips = s("WELCOME_CHIPS")?.toInt() ?: 10,
                defaultRatePerMinute = s("DEFAULT_RATE_PER_MINUTE")?.toInt() ?: 2,
                autoApprove = s("AUTO_APPROVE")?.let { it == "true" } ?: true,
                requireVerifiedCallers = b("REQUIRE_VERIFIED_CALLERS"),
                publicBaseUrl = s("PUBLIC_BASE_URL") ?: s("RENDER_EXTERNAL_URL") ?: "",
                payoutPaisePerChip = s("PAYOUT_PAISE_PER_CHIP")?.toInt() ?: com.voiceconnect.core.domain.Payouts.DEFAULT_PAISE_PER_CHIP,
                minPayoutPaise = s("MIN_PAYOUT_PAISE")?.toLong() ?: com.voiceconnect.core.domain.Payouts.DEFAULT_MIN_PAYOUT_PAISE,
                requireListenerSelfie = s("REQUIRE_LISTENER_SELFIE")?.let { it == "true" } ?: true,
                firebaseServiceAccountJson = s("FIREBASE_SERVICE_ACCOUNT_JSON"),
            )
        }

        /** Accepts a JDBC URL or a `postgres://user:pass@host:port/db` URL. */
        fun jdbc(raw: String?): Triple<String, String?, String?> {
            if (raw == null) return Triple("", null, null)
            if (raw.startsWith("jdbc:")) return Triple(raw, null, null)
            val u = java.net.URI(raw)
            val (user, pass) = (u.userInfo ?: ":").split(":", limit = 2).let { it[0] to it.getOrNull(1) }
            val port = if (u.port > 0) ":${u.port}" else ""
            return Triple("jdbc:postgresql://${u.host}$port${u.path}?sslmode=prefer", user.ifBlank { null }, pass)
        }
    }
}
