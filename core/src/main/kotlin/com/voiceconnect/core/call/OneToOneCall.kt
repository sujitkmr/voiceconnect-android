package com.voiceconnect.core.call

/**
 * Symmetric 1-to-1 call setup. Both phones run the same machine; either can call and either can answer.
 *
 * Pure logic: it never touches the network or audio. Every input returns a list of [CallEffect]s that the
 * app carries out (send a message, ring, join voice...). That keeps it unit-testable.
 */

enum class CallPhase { IDLE, CALLING, RINGING, CONNECTED, ENDED }

/** Messages the two phones send each other, straight to the other phone's ID. */
sealed interface CallSignal {
    val callId: String

    data class Invite(override val callId: String, val name: String) : CallSignal
    data class Accept(override val callId: String) : CallSignal
    data class Decline(override val callId: String, val busy: Boolean = false) : CallSignal
    data class Cancel(override val callId: String) : CallSignal
    data class End(override val callId: String) : CallSignal

    fun encode(): String = when (this) {
        is Invite -> "invite|$callId|${name.replace("|", " ")}"
        is Accept -> "accept|$callId"
        is Decline -> "decline|$callId|${if (busy) "busy" else ""}"
        is Cancel -> "cancel|$callId"
        is End -> "end|$callId"
    }

    companion object {
        fun decode(text: String): CallSignal? {
            val p = text.split("|")
            val id = p.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
            return when (p[0]) {
                "invite" -> Invite(id, p.getOrNull(2).orEmpty())
                "accept" -> Accept(id)
                "decline" -> Decline(id, p.getOrNull(2) == "busy")
                "cancel" -> Cancel(id)
                "end" -> End(id)
                else -> null
            }
        }
    }
}

enum class EndReason {
    YOU_HUNG_UP, THEY_HUNG_UP, YOU_CANCELLED, THEY_DECLINED, YOU_DECLINED, THEY_ARE_BUSY,
    NO_ANSWER, MISSED, THEY_WENT_OFFLINE, VOICE_FAILED;

    fun text(name: String): String = when (this) {
        YOU_HUNG_UP -> "Call ended"
        THEY_HUNG_UP -> "$name hung up"
        YOU_CANCELLED -> "Call cancelled"
        THEY_DECLINED -> "$name declined"
        YOU_DECLINED -> "Call declined"
        THEY_ARE_BUSY -> "$name is busy"
        NO_ANSWER -> "No answer"
        MISSED -> "Missed call from $name"
        THEY_WENT_OFFLINE -> "$name went offline"
        VOICE_FAILED -> "Couldn't connect the call"
    }
}

sealed interface CallEffect {
    data class Send(val to: String, val signal: CallSignal) : CallEffect
    data object StartRingback : CallEffect
    data object StartRingtone : CallEffect
    data object StopTones : CallEffect
    data class StartTimeout(val ms: Long) : CallEffect
    data object CancelTimeout : CallEffect
    data class JoinVoice(val channel: String) : CallEffect
    data object LeaveVoice : CallEffect
    data class SetBusy(val busy: Boolean) : CallEffect
}

data class CallState(
    val phase: CallPhase = CallPhase.IDLE,
    val peerId: String? = null,
    val peerName: String = "",
    val callId: String? = null,
    val outgoing: Boolean = false,
    val endReason: EndReason? = null,
) {
    val endText: String get() = endReason?.text(peerName).orEmpty()
    val active: Boolean get() = phase == CallPhase.CALLING || phase == CallPhase.RINGING || phase == CallPhase.CONNECTED
}

class OneToOneCall(
    private val myId: String,
    private val myName: () -> String,
    private val newCallId: () -> String,
    private val ringTimeoutMs: Long = 30_000,
) {
    var state = CallState()
        private set

    private val free get() = state.phase == CallPhase.IDLE || state.phase == CallPhase.ENDED

    /** Start a call to [peerId]. Ignored while another call is going on. */
    fun dial(peerId: String, peerName: String): List<CallEffect> {
        if (!free || peerId == myId) return emptyList()
        val id = newCallId()
        state = CallState(CallPhase.CALLING, peerId, peerName, id, outgoing = true)
        return listOf(
            CallEffect.SetBusy(true),
            CallEffect.Send(peerId, CallSignal.Invite(id, myName())),
            CallEffect.StartRingback,
            CallEffect.StartTimeout(ringTimeoutMs),
        )
    }

    fun accept(): List<CallEffect> {
        val s = state
        if (s.phase != CallPhase.RINGING) return emptyList()
        state = s.copy(phase = CallPhase.CONNECTED)
        return listOf(CallEffect.CancelTimeout, CallEffect.StopTones, CallEffect.Send(s.peerId!!, CallSignal.Accept(s.callId!!)), CallEffect.JoinVoice(channel(s.callId)))
    }

    fun decline(): List<CallEffect> {
        val s = state
        if (s.phase != CallPhase.RINGING) return emptyList()
        return listOf(CallEffect.Send(s.peerId!!, CallSignal.Decline(s.callId!!))) + end(EndReason.YOU_DECLINED)
    }

    fun hangUp(): List<CallEffect> {
        val s = state
        return when (s.phase) {
            CallPhase.CALLING -> listOf(CallEffect.Send(s.peerId!!, CallSignal.Cancel(s.callId!!))) + end(EndReason.YOU_CANCELLED)
            CallPhase.CONNECTED -> listOf(CallEffect.Send(s.peerId!!, CallSignal.End(s.callId!!))) + end(EndReason.YOU_HUNG_UP)
            CallPhase.RINGING -> decline()
            else -> emptyList()
        }
    }

    fun onSignal(from: String, signal: CallSignal, knownName: String? = null): List<CallEffect> {
        val s = state
        val sameCall = signal.callId == s.callId && from == s.peerId
        return when (signal) {
            is CallSignal.Invite -> when {
                free -> {
                    val name = signal.name.ifBlank { knownName ?: "Someone" }
                    state = CallState(CallPhase.RINGING, from, name, signal.callId, outgoing = false)
                    listOf(CallEffect.SetBusy(true), CallEffect.StartRingtone, CallEffect.StartTimeout(ringTimeoutMs + 5_000))
                }
                // Both pressed Call at the same moment. The phone with the smaller ID keeps its own call;
                // the other one drops its call and answers, so the two meet in one call.
                s.phase == CallPhase.CALLING && from == s.peerId ->
                    if (myId < from) emptyList()
                    else {
                        state = s.copy(phase = CallPhase.CONNECTED, callId = signal.callId, outgoing = false)
                        listOf(CallEffect.CancelTimeout, CallEffect.StopTones, CallEffect.Send(from, CallSignal.Accept(signal.callId)), CallEffect.JoinVoice(channel(signal.callId)))
                    }
                s.phase == CallPhase.RINGING && sameCall -> emptyList() // duplicate
                else -> listOf(CallEffect.Send(from, CallSignal.Decline(signal.callId, busy = true)))
            }
            is CallSignal.Accept -> when {
                sameCall && s.phase == CallPhase.CALLING -> {
                    state = s.copy(phase = CallPhase.CONNECTED)
                    listOf(CallEffect.CancelTimeout, CallEffect.StopTones, CallEffect.JoinVoice(channel(signal.callId)))
                }
                sameCall && s.phase == CallPhase.CONNECTED -> emptyList()
                // They answered a call we already gave up on: tell them it's over so they don't wait.
                else -> listOf(CallEffect.Send(from, CallSignal.End(signal.callId)))
            }
            is CallSignal.Decline -> if (sameCall && s.phase == CallPhase.CALLING) end(if (signal.busy) EndReason.THEY_ARE_BUSY else EndReason.THEY_DECLINED) else emptyList()
            is CallSignal.Cancel -> if (sameCall && s.phase == CallPhase.RINGING) end(EndReason.MISSED) else emptyList()
            is CallSignal.End -> if (sameCall && s.active) end(EndReason.THEY_HUNG_UP) else emptyList()
        }
    }

    fun onTimeout(): List<CallEffect> {
        val s = state
        return when (s.phase) {
            CallPhase.CALLING -> listOf(CallEffect.Send(s.peerId!!, CallSignal.Cancel(s.callId!!))) + end(EndReason.NO_ANSWER)
            CallPhase.RINGING -> end(EndReason.MISSED)
            else -> emptyList()
        }
    }

    fun onPeerOffline(peerId: String): List<CallEffect> =
        if (state.active && state.peerId == peerId) end(EndReason.THEY_WENT_OFFLINE) else emptyList()

    /** Voice never connected or dropped for good. */
    fun onVoiceFailed(): List<CallEffect> {
        val s = state
        if (s.phase != CallPhase.CONNECTED) return emptyList()
        return listOf(CallEffect.Send(s.peerId!!, CallSignal.End(s.callId!!))) + end(EndReason.VOICE_FAILED)
    }

    /** The "call ended" note has been shown; back to the main screen. */
    fun dismissEnded() {
        if (state.phase == CallPhase.ENDED) state = CallState()
    }

    private fun end(reason: EndReason): List<CallEffect> {
        state = state.copy(phase = CallPhase.ENDED, endReason = reason)
        return listOf(CallEffect.CancelTimeout, CallEffect.StopTones, CallEffect.LeaveVoice, CallEffect.SetBusy(false))
    }

    companion object {
        fun channel(callId: String) = "vc1to1$callId"
    }
}
