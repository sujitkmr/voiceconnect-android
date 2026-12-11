package com.voiceconnect.app.call

import com.voiceconnect.app.data.CallTicket
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Media states reported by the voice transport.
 * RINGING = we are in the call channel and waiting for the other person; CONNECTED = they are in it too;
 * ENDED = they left. The server's call status is the authority for billing; this only drives audio and UI.
 */
enum class MediaState { IDLE, CONNECTING, RINGING, CONNECTED, RECONNECTING, ENDED, FAILED }

/**
 * Real-time voice transport. The app talks only to this interface, so the provider can be swapped
 * without touching the UI. Audio is never recorded by the app.
 */
interface CallEngine {
    val state: StateFlow<MediaState>
    fun join(ticket: CallTicket)
    fun setMuted(muted: Boolean)
    fun setSpeaker(on: Boolean)
    fun setHold(onHold: Boolean)
    fun leave()
}

/**
 * Used when the server has no voice provider configured: the call rings, connects and bills through
 * the server, but carries no audio. The UI says so, so no one mistakes it for a working call.
 */
class NoAudioCallEngine : CallEngine {
    private val _state = MutableStateFlow(MediaState.IDLE)
    override val state: StateFlow<MediaState> = _state
    override fun join(ticket: CallTicket) { _state.value = MediaState.RINGING }
    override fun setMuted(muted: Boolean) = Unit
    override fun setSpeaker(on: Boolean) = Unit
    override fun setHold(onHold: Boolean) = Unit
    override fun leave() { _state.value = MediaState.ENDED }
}
