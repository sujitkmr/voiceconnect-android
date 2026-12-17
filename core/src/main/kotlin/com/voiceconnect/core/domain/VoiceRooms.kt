package com.voiceconnect.core.domain

import kotlin.random.Random

/**
 * Rules for the test-only Voice test rooms. With no server, phones meet by a private 6-digit
 * room code. A room holds two people: a third phone that joins is turned away and is never heard.
 */
object VoiceRooms {
    const val CODE_LENGTH = 6
    const val MAX_PEOPLE = 2

    /** A fresh random code, never starting with 0 so it reads clearly. */
    fun newCode(random: Random = Random.Default): String =
        (random.nextInt(1, 10).toString() + (1 until CODE_LENGTH).joinToString("") { random.nextInt(0, 10).toString() })

    /** Keeps only digits, at most six, as the person types. */
    fun cleanInput(raw: String): String = raw.filter { it.isDigit() }.take(CODE_LENGTH)

    fun codeError(code: String): String? = when {
        code.isBlank() -> "Enter the 6-digit room code"
        code.length != CODE_LENGTH || !code.all { it.isDigit() } -> "Room codes have 6 digits"
        else -> null
    }

    /** The Agora channel for a code. The prefix keeps test rooms apart from real call channels. */
    fun channelFor(code: String): String {
        require(codeError(code) == null) { "bad room code" }
        return "vctest-$code"
    }
}

/**
 * Tracks who is in a room from this phone's side. The first other person is the partner; anyone
 * after that is muted. If this phone arrives when the room already has a pair, it must leave.
 */
class RoomGuard {
    enum class Action { PARTNER, MUTE_EXTRA, IGNORE }

    private val partnerLock = Any()
    var partner: Int? = null
        private set
    private val extras = mutableSetOf<Int>()
    private var joinedSelfMs: Long? = null
    private var othersAtJoin = 0

    fun onSelfJoined(nowMs: Long) = synchronized(partnerLock) { joinedSelfMs = nowMs; othersAtJoin = 0 }

    /** A remote person appeared. [nowMs] lets the guard tell people already in the room from new arrivals. */
    fun onUserJoined(uid: Int, nowMs: Long): Action = synchronized(partnerLock) {
        if (uid == partner || uid in extras) return Action.IGNORE
        val joined = joinedSelfMs
        if (joined != null && nowMs - joined <= SETTLE_MS) othersAtJoin++
        if (partner == null) { partner = uid; Action.PARTNER } else { extras += uid; Action.MUTE_EXTRA }
    }

    fun onUserLeft(uid: Int) = synchronized(partnerLock) {
        if (uid == partner) partner = null
        extras -= uid
    }

    /** True when this phone walked into a room that already had two people. */
    fun roomWasFull(): Boolean = synchronized(partnerLock) { othersAtJoin >= VoiceRooms.MAX_PEOPLE }

    val hasPartner: Boolean get() = partner != null

    companion object { const val SETTLE_MS = 2_500L }
}
