package com.voiceconnect.core.domain

/**
 * Listener earnings rules. A listener earns a fixed amount for every chip a caller spends on a call with her
 * (₹0.40 by default, set on the server). Payouts go to her UPI ID once her ID is verified.
 */
object Payouts {
    const val DEFAULT_PAISE_PER_CHIP = 40
    const val DEFAULT_MIN_PAYOUT_PAISE = 500_00L

    private val UPI = Regex("^[A-Za-z0-9._-]{2,256}@[A-Za-z][A-Za-z0-9.]{1,63}$")
    private val PAN = Regex("^[A-Z]{5}[0-9]{4}[A-Z]$")

    fun earningPaise(chips: Int, paisePerChip: Int): Long = chips.coerceAtLeast(0).toLong() * paisePerChip.coerceAtLeast(0)

    fun upiError(raw: String): String? = when {
        raw.isBlank() -> "Enter your UPI ID"
        !UPI.matches(raw.trim()) -> "Enter a valid UPI ID, like name@bank"
        else -> null
    }

    fun normalisePan(raw: String): String = raw.filter { it.isLetterOrDigit() }.uppercase()

    fun panError(raw: String): String? = when {
        raw.isBlank() -> "Enter your PAN"
        !PAN.matches(normalisePan(raw)) -> "Enter a valid PAN, like ABCDE1234F"
        else -> null
    }

    fun maskPan(pan: String): String = normalisePan(pan).let { if (it.length == 10) "••••••${it.takeLast(4)}" else "" }

    fun requestError(availablePaise: Long, minPaise: Long, hasDetails: Boolean, idVerified: Boolean): String? = when {
        !idVerified -> "Verify your ID before your first payout"
        !hasDetails -> "Add your UPI ID and PAN first"
        availablePaise < minPaise -> "You can withdraw once you have ${rupees(minPaise)}"
        else -> null
    }

    fun rupees(paise: Long): String {
        val r = paise / 100
        val p = paise % 100
        return if (p == 0L) "₹$r" else "₹$r.${p.toString().padStart(2, '0')}"
    }
}
