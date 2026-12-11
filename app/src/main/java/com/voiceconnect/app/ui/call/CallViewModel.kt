package com.voiceconnect.app.ui.call

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.voiceconnect.app.call.CallEngine
import com.voiceconnect.app.call.MediaState
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.CallReceipt
import com.voiceconnect.app.data.CallRepository
import com.voiceconnect.app.data.CallTicket
import com.voiceconnect.app.data.DiscoveryRepository
import com.voiceconnect.app.data.SafetyRepository
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.payment.CallMeter
import com.voiceconnect.core.safety.ReportReason
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class CallPhase { PREPARING, CALLING, RINGING, CONNECTED, ON_HOLD, ENDING, ENDED, FAILED }

data class CallUiState(
    val peer: Profile? = null,
    val phase: CallPhase = CallPhase.PREPARING,
    val connectedSeconds: Int = 0,
    val holdSeconds: Int = 0,
    val muted: Boolean = false,
    val speaker: Boolean = false,
    val ratePerMinute: Int = 0,
    val startingBalance: Int = 0,
    val chipsSoFar: Int = 0,
    val lowBalanceWarning: Boolean = false,
    val endedForBalance: Boolean = false,
    val receipt: CallReceipt? = null,
    val error: String? = null,
    val message: String? = null,
)

/**
 * Runs one outgoing call: asks the server for a call ticket (which checks balance, blocks and
 * availability), joins the voice channel, meters connected time, warns a minute before chips run
 * out, ends the call automatically when they do, and settles the charge with the server.
 */
class CallViewModel(
    private val peerId: String,
    private val calls: CallRepository,
    private val discovery: DiscoveryRepository,
    private val safety: SafetyRepository,
    private val engine: CallEngine,
) : ViewModel() {
    private val _state = MutableStateFlow(CallUiState())
    val state: StateFlow<CallUiState> = _state
    private var ticket: CallTicket? = null
    private var meter: CallMeter? = null
    private var ticker: Job? = null
    private var started = false

    /** Called once microphone permission is granted. */
    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            try {
                val peer = discovery.profile(peerId)
                _state.update { it.copy(peer = peer, phase = CallPhase.CALLING) }
                val t = calls.startCall(peerId)
                ticket = t
                meter = CallMeter(t.ratePerMinuteChips, t.graceSeconds)
                _state.update { it.copy(ratePerMinute = t.ratePerMinuteChips, startingBalance = t.balanceChips) }
                engine.join(t.callId, t.rtcToken)
                engine.state.collect { onMedia(it) }
            } catch (e: AppException) {
                _state.update { it.copy(phase = CallPhase.FAILED, error = e.userMessage) }
            }
        }
    }

    private fun onMedia(m: MediaState) {
        when (m) {
            MediaState.CONNECTING -> _state.update { it.copy(phase = CallPhase.CALLING) }
            MediaState.RINGING -> _state.update { it.copy(phase = CallPhase.RINGING) }
            MediaState.CONNECTED, MediaState.RECONNECTING -> if (_state.value.phase !in setOf(CallPhase.CONNECTED, CallPhase.ON_HOLD)) {
                _state.update { it.copy(phase = CallPhase.CONNECTED) }
                startTicker()
            }
            MediaState.FAILED -> if (_state.value.phase !in setOf(CallPhase.ENDING, CallPhase.ENDED)) {
                _state.update { it.copy(error = "The call couldn't connect. You have not been charged for unconnected time.") }
                hangUp()
            }
            MediaState.ENDED -> if (_state.value.phase in setOf(CallPhase.CONNECTED, CallPhase.ON_HOLD)) hangUp()
            MediaState.IDLE -> Unit
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                val m = meter ?: continue
                val s = _state.value
                val seconds = s.connectedSeconds + 1
                val hold = if (s.phase == CallPhase.ON_HOLD) s.holdSeconds + 1 else s.holdSeconds
                _state.update {
                    it.copy(
                        connectedSeconds = seconds,
                        holdSeconds = hold,
                        chipsSoFar = m.chargeFor(seconds),
                        lowBalanceWarning = m.shouldWarnLowBalance(seconds, it.startingBalance),
                    )
                }
                if (m.mustEnd(seconds, s.startingBalance)) {
                    _state.update { it.copy(endedForBalance = true) }
                    hangUp()
                }
            }
        }
    }

    fun toggleMute() {
        val v = !_state.value.muted
        engine.setMuted(v)
        _state.update { it.copy(muted = v) }
    }

    fun toggleSpeaker() {
        val v = !_state.value.speaker
        engine.setSpeaker(v)
        _state.update { it.copy(speaker = v) }
    }

    fun toggleHold() {
        val s = _state.value
        if (s.phase != CallPhase.CONNECTED && s.phase != CallPhase.ON_HOLD) return
        val hold = s.phase == CallPhase.CONNECTED
        engine.setHold(hold)
        _state.update { it.copy(phase = if (hold) CallPhase.ON_HOLD else CallPhase.CONNECTED) }
    }

    fun hangUp() {
        val s = _state.value
        if (s.phase == CallPhase.ENDING || s.phase == CallPhase.ENDED) return
        ticker?.cancel()
        engine.leave()
        val t = ticket
        if (t == null) {
            _state.update { it.copy(phase = CallPhase.ENDED) }
            return
        }
        _state.update { it.copy(phase = CallPhase.ENDING) }
        viewModelScope.launch {
            try {
                val receipt = calls.endCall(t.callId, _state.value.connectedSeconds)
                _state.update { it.copy(phase = CallPhase.ENDED, receipt = receipt) }
            } catch (e: AppException) {
                // The server also ends calls from its side when heartbeats stop, so the charge still settles.
                _state.update { it.copy(phase = CallPhase.ENDED, error = e.userMessage) }
            }
        }
    }

    fun report(reason: ReportReason, note: String, alsoBlock: Boolean) = viewModelScope.launch {
        try {
            safety.report(peerId, reason, note, ticket?.callId, alsoBlock)
            _state.update { it.copy(message = "Report sent. Our team will review it.") }
            if (alsoBlock) hangUp()
        } catch (e: AppException) {
            _state.update { it.copy(message = e.userMessage) }
        }
    }

    fun block() = viewModelScope.launch {
        try {
            safety.block(peerId)
            _state.update { it.copy(message = "Blocked.") }
            hangUp()
        } catch (e: AppException) {
            _state.update { it.copy(message = e.userMessage) }
        }
    }

    fun messageShown() = _state.update { it.copy(message = null) }

    override fun onCleared() {
        if (_state.value.phase in setOf(CallPhase.CALLING, CallPhase.RINGING, CallPhase.CONNECTED, CallPhase.ON_HOLD)) engine.leave()
        super.onCleared()
    }
}
