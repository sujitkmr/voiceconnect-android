package com.voiceconnect.core.payment

/**
 * Per-minute call charging. The server is the authority; the app uses the same rules to show the
 * running cost and to warn before the balance runs out.
 *
 * Rules (also stated in the Terms and on the pre-call screen):
 * - Calls are charged per started minute at the rate shown before the call.
 * - The first [graceSeconds] after connection are free, so a misdial or a dropped connection costs nothing.
 * - Time on hold is charged like talk time, because the line stays reserved.
 * - Charging starts only when the listener answers (connected time), never while ringing.
 * - Charged by the whole minute, never by the second.
 * - A low-balance warning shows when [LOW_BALANCE_WARNING_SECONDS] (2 minutes) of talk time are left.
 * - A call ends automatically when the balance cannot pay for the next minute.
 */
class CallMeter(
    val ratePerMinuteChips: Int,
    val graceSeconds: Int = 10,
) {
    init {
        require(ratePerMinuteChips >= 0)
        require(graceSeconds >= 0)
    }

    fun billableMinutes(connectedSeconds: Int): Int = when {
        connectedSeconds <= graceSeconds -> 0
        else -> (connectedSeconds + 59) / 60
    }

    fun chargeFor(connectedSeconds: Int): Int = billableMinutes(connectedSeconds) * ratePerMinuteChips

    /** Whole minutes the balance pays for. Free calls are unlimited (null). */
    fun affordableMinutes(balanceChips: Int): Int? =
        if (ratePerMinuteChips == 0) null else (balanceChips.coerceAtLeast(0) / ratePerMinuteChips)

    fun canStart(balanceChips: Int): Boolean = ratePerMinuteChips == 0 || balanceChips >= ratePerMinuteChips

    /** Seconds of connected time the balance covers, or null when free. */
    fun maxConnectedSeconds(balanceChips: Int): Int? = affordableMinutes(balanceChips)?.let { it * 60 }

    fun secondsLeft(connectedSeconds: Int, balanceChips: Int): Int? =
        maxConnectedSeconds(balanceChips)?.let { (it - connectedSeconds).coerceAtLeast(0) }

    fun shouldWarnLowBalance(connectedSeconds: Int, balanceChips: Int, warnBeforeSeconds: Int = LOW_BALANCE_WARNING_SECONDS): Boolean {
        val left = secondsLeft(connectedSeconds, balanceChips) ?: return false
        return left in 1..warnBeforeSeconds
    }

    fun mustEnd(connectedSeconds: Int, balanceChips: Int): Boolean {
        val max = maxConnectedSeconds(balanceChips) ?: return false
        return connectedSeconds >= max
    }

    /** True before a call when the balance only covers [LOW_BALANCE_WARNING_SECONDS] or less. */
    fun balanceIsLowForCall(balanceChips: Int): Boolean {
        val max = maxConnectedSeconds(balanceChips) ?: return false
        return max <= LOW_BALANCE_WARNING_SECONDS
    }

    companion object {
        const val LOW_BALANCE_WARNING_SECONDS = 120
    }
}
