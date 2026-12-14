package com.voiceconnect.core.domain

/** The per-minute rate a listener charges, in chips (1 chip = ₹1 before recharge bonus). */
object ListenerRate {
    const val MIN = 1
    const val MAX = 20
    const val DEFAULT = 3

    fun error(rate: Int?): String? = when {
        rate == null -> "Set your rate per minute"
        rate < MIN || rate > MAX -> "Rate must be between $MIN and $MAX chips per minute"
        else -> null
    }
}
