package com.voiceconnect.core.payment

/**
 * Recharge bonus: every rupee buys one chip, plus extra talk time by amount.
 *
 * | Amount            | Extra |
 * |-------------------|-------|
 * | up to ₹100        | 10%   |  (₹100 -> 110 chips)
 * | ₹101 to ₹199      | 15%   |
 * | ₹200 to ₹299      | 20%   |  (a boundary amount gets the higher tier)
 * | ₹300 to ₹399      | 30%   |
 * | ₹400 and above    | 50%   |  (above ₹500 stays at 50%)
 *
 * Bonus chips are rounded down to whole chips.
 */
object RechargeBonus {
    const val PAISE_PER_CHIP = 100L

    /** Smallest custom amount a user can type. Below this, the fixed ₹100 pack is the option. */
    const val CUSTOM_MIN_RUPEES = 101
    const val CUSTOM_MAX_RUPEES = 10_000

    fun bonusPercent(rupees: Int): Int = when {
        rupees <= 0 -> 0
        rupees <= 100 -> 10
        rupees < 200 -> 15
        rupees < 300 -> 20
        rupees < 400 -> 30
        else -> 50
    }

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
            rupees < CUSTOM_MIN_RUPEES -> "Custom amount must be more than ₹100"
            rupees > CUSTOM_MAX_RUPEES -> "Custom amount can be up to ₹${CUSTOM_MAX_RUPEES}"
            else -> null
        }
    }

    /** Product ID used for a custom amount, so the server can recompute the chips itself. */
    fun customProductId(rupees: Int) = "custom_$rupees"

    fun rupeesFromCustomProductId(productId: String): Int? =
        productId.removePrefix("custom_").takeIf { productId.startsWith("custom_") }?.toIntOrNull()
}
