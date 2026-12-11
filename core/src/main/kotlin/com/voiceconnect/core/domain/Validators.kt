package com.voiceconnect.core.domain

/** Field validation shared by the app and mirrored on the server. Returns null when valid. */
object Validators {
    private val INDIAN_MOBILE = Regex("^[6-9]\\d{9}$")
    private val EMAIL = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
    private val OTP = Regex("^\\d{6}$")
    private val NAME = Regex("^[\\p{L}\\p{M} .'-]{2,40}$")

    const val BIO_MAX = 200
    const val MIN_LANGUAGES = 1

    /** Strips spaces, dashes and a leading +91 or 0 so pasted numbers validate. */
    fun normaliseIndianMobile(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return when {
            digits.length == 12 && digits.startsWith("91") -> digits.drop(2)
            digits.length == 11 && digits.startsWith("0") -> digits.drop(1)
            else -> digits
        }
    }

    fun mobileError(raw: String): String? {
        val n = normaliseIndianMobile(raw)
        return when {
            n.isEmpty() -> "Enter your mobile number"
            n.length != 10 -> "Mobile number must have 10 digits"
            !INDIAN_MOBILE.matches(n) -> "Enter a valid Indian mobile number"
            else -> null
        }
    }

    fun emailError(raw: String): String? = when {
        raw.isBlank() -> "Enter your email"
        !EMAIL.matches(raw.trim()) -> "Enter a valid email address"
        else -> null
    }

    fun otpError(raw: String): String? = if (OTP.matches(raw)) null else "Enter the 6-digit code"

    fun nameError(raw: String): String? = when {
        raw.isBlank() -> "Enter your name"
        !NAME.matches(raw.trim()) -> "Use 2 to 40 letters"
        else -> null
    }

    fun requiredError(raw: String, field: String): String? = if (raw.isBlank()) "Enter your $field" else null

    fun bioError(raw: String): String? = if (raw.length > BIO_MAX) "Keep it under $BIO_MAX characters" else null

    /** Masks a mobile number for display, e.g. +91 98••• ••210. */
    fun maskMobile(tenDigits: String): String =
        if (tenDigits.length != 10) tenDigits
        else "+91 ${tenDigits.take(2)}••• ••${tenDigits.takeLast(3)}"
}
