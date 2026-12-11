package com.voiceconnect.app.call

import com.voiceconnect.app.data.CallTicket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Simulated transport for the demo flavour. The demo server decides when the call is answered. No audio is captured. */
class DemoCallEngine(private val scope: CoroutineScope) : CallEngine {
    private val _state = MutableStateFlow(MediaState.IDLE)
    override val state: StateFlow<MediaState> = _state
    private var job: Job? = null

    override fun join(ticket: CallTicket) {
        job?.cancel()
        job = scope.launch {
            _state.value = MediaState.CONNECTING
            delay(600)
            _state.value = MediaState.RINGING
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
