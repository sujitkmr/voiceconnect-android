package com.voiceconnect.app.call

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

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
