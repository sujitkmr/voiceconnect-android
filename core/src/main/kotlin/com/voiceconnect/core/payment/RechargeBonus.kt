package com.voiceconnect.core.payment

/**
 * Recharge: every rupee buys one chip (shown to callers as ₹1 of balance). No extra talk time on any
 * amount (person's rule, v1.5.0). [bonusPercent] stays so older code and the server keep compiling; it is 0.
 */
object RechargeBonus {
    const val PAISE_PER_CHIP = 100L

    /** Smallest custom amount a user can type. Below this, the fixed ₹100 pack is the option. */
    const val CUSTOM_MIN_RUPEES = 50
    const val CUSTOM_MAX_RUPEES = 10_000

    fun bonusPercent(@Suppress("UNUSED_PARAMETER") rupees: Int): Int = 0

    fun baseChips(rupees: Int): Int = rupees.coerceAtLeast(0)

    fun bonusChips(rupees: Int): Int = baseChips(rupees) * bonusPercent(rupees) / 100

    fun totalChips(rupees: Int): Int = baseChips(rupees) + bonusChips(rupees)

    /** Validates what the user typed in the custom amount box. Returns an error message or null. */
    fun customAmountError(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "Enter an amount"
        if (!trimmed.all { it.isDigit() }) return "Enter a whole rupee amount"
        val rupees = trimmed.take(7).toIntOrNull() ?: return "Enter a valid amount"
        return when {
            rupees < CUSTOM_MIN_RUPEES -> "Minimum amount is ₹$CUSTOM_MIN_RUPEES"
            rupees > CUSTOM_MAX_RUPEES -> "Custom amount can be up to ₹${CUSTOM_MAX_RUPEES}"
            else -> null
        }
    }

    /** Product ID used for a custom amount, so the server can recompute the chips itself. */
    fun customProductId(rupees: Int) = "custom_$rupees"

    fun rupeesFromCustomProductId(productId: String): Int? =
        productId.removePrefix("custom_").takeIf { productId.startsWith("custom_") }?.toIntOrNull()
}
