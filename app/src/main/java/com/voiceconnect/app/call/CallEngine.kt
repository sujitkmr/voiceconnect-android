package com.voiceconnect.app.call

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class MediaState { IDLE, CONNECTING, RINGING, CONNECTED, RECONNECTING, ENDED, FAILED }

/**
 * Real-time voice transport. The app talks only to this interface, so the provider
 * (WebRTC, LiveKit, Agora, 100ms, ...) can be chosen and swapped without touching the UI.
 * Audio is never recorded by the app.
 */
interface CallEngine {
    val state: StateFlow<MediaState>
    fun join(callId: String, rtcToken: String)
    fun setMuted(muted: Boolean)
    fun setSpeaker(on: Boolean)
    fun setHold(onHold: Boolean)
    fun leave()
}

/** Simulated transport for the demo flavour: rings for two seconds, then connects. No audio is captured. */
class DemoCallEngine(private val scope: CoroutineScope) : CallEngine {
    private val _state = MutableStateFlow(MediaState.IDLE)
    override val state: StateFlow<MediaState> = _state
    private var job: Job? = null

    override fun join(callId: String, rtcToken: String) {
        job?.cancel()
        job = scope.launch {
            _state.value = MediaState.CONNECTING
            delay(800)
            _state.value = MediaState.RINGING
            delay(2000)
            _state.value = MediaState.CONNECTED
        }
    }

    override fun setMuted(muted: Boolean) = Unit
    override fun setSpeaker(on: Boolean) = Unit
    override fun setHold(onHold: Boolean) = Unit

    override fun leave() {
        job?.cancel()
        _state.value = MediaState.ENDED
    }
}

/**
 * Production placeholder until a voice provider is chosen (see docs/production-deployment-checklist.md).
 * It fails visibly instead of pretending to connect, so no build can ship a fake call.
 */
class UnconfiguredCallEngine : CallEngine {
    private val _state = MutableStateFlow(MediaState.IDLE)
    override val state: StateFlow<MediaState> = _state
    override fun join(callId: String, rtcToken: String) { _state.value = MediaState.FAILED }
    override fun setMuted(muted: Boolean) = Unit
    override fun setSpeaker(on: Boolean) = Unit
    override fun setHold(onHold: Boolean) = Unit
    override fun leave() { _state.value = MediaState.ENDED }
}
