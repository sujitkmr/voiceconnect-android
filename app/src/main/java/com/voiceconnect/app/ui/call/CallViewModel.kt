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
    /** Whole minutes of talk time the balance still covers (speaker only). */
    val minutesLeft: Int? = null,
    val endedForBalance: Boolean = false,
    val receipt: CallReceipt? = null,
    /** True when the server has no voice provider yet: the call connects but carries no sound. */
    val noAudio: Boolean = false,
    val incoming: Boolean = false,
    val error: String? = null,
    val message: String? = null,
)

/**
 * Runs one call. Outgoing: asks the server for a ticket (which checks balance, blocks and availability),
 * joins the voice channel and waits for the other person to answer. Incoming ([incomingCallId] set):
 * accepts on the server and joins. Both sides send a heartbeat that also tells them when the other side
 * answered or hung up. The server times and charges the call; the app shows the running cost, warns a
 * minute before chips run out, and ends the call when they do.
 */
class CallViewModel(
    private val peerId: String,
    private val incomingCallId: String?,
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
    private var poller: Job? = null
    private var started = false

    /** Called once microphone permission is granted. */
    fun start() {
        if (started) return
        started = true
        viewModelScope.launch {
            try {
                val peer = runCatching { discovery.profile(peerId) }.getOrNull()
                _state.update { it.copy(peer = peer, phase = CallPhase.CALLING, incoming = incomingCallId != null) }
                val t = if (incomingCallId != null) calls.accept(incomingCallId) else calls.startCall(peerId)
                ticket = t
                meter = CallMeter(t.ratePerMinuteChips, t.graceSeconds)
                _state.update {
                    it.copy(
                        ratePerMinute = if (incomingCallId != null) 0 else t.ratePerMinuteChips,
                        startingBalance = t.balanceChips,
                        noAudio = t.rtcAppId.isBlank() && t.rtcToken != "demo",
                    )
                }
                engine.join(t)
                if (incomingCallId != null) markConnected()
                startPolling(t.callId)
                engine.state.collect { onMedia(it) }
            } catch (e: AppException) {
                _state.update { it.copy(phase = CallPhase.FAILED, error = e.userMessage) }
            }
        }
    }

    /** Heartbeat: every 2 s while ringing, every 10 s once connected. */
    private fun startPolling(callId: String) {
        poller?.cancel()
        poller = viewModelScope.launch {
            while (isActive) {
                val ringing = _state.value.phase in setOf(CallPhase.CALLING, CallPhase.RINGING)
                delay(if (ringing) 2_000 else 10_000)
                val st = try { calls.heartbeat(callId) } catch (e: AppException) { continue }
                when (st.status) {
                    "RINGING" -> if (_state.value.phase == CallPhase.CALLING) _state.update { it.copy(phase = CallPhase.RINGING) }
                    "CONNECTED" -> markConnected()
                    "ENDED" -> {
                        val why = when (st.endReason) {
                            "DECLINED" -> "${_state.value.peer?.displayName ?: "They"} can't talk right now."
                            "MISSED" -> "No answer. Try again later."
                            "ENDED_LOW_BALANCE" -> "The call ended because your balance ran out."
                            else -> null
                        }
                        if (why != null) _state.update { it.copy(message = why) }
                        hangUp()
                    }
                }
            }
        }
    }

    private fun markConnected() {
        if (_state.value.phase in setOf(CallPhase.PREPARING, CallPhase.CALLING, CallPhase.RINGING)) {
            _state.update { it.copy(phase = CallPhase.CONNECTED) }
            startTicker()
        }
    }

    private fun onMedia(m: MediaState) {
        when (m) {
            MediaState.CONNECTING -> Unit
            MediaState.RINGING -> if (_state.value.phase == CallPhase.CALLING && !_state.value.incoming) _state.update { it.copy(phase = CallPhase.RINGING) }
            MediaState.CONNECTED, MediaState.RECONNECTING -> markConnected()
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
                        chipsSoFar = if (it.incoming) 0 else m.chargeFor(seconds),
                        lowBalanceWarning = !it.incoming && m.shouldWarnLowBalance(seconds, it.startingBalance),
                        minutesLeft = if (it.incoming) null else m.secondsLeft(seconds, it.startingBalance)?.let { left -> (left + 59) / 60 },
                    )
                }
                if (!s.incoming && m.mustEnd(seconds, s.startingBalance)) {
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
        poller?.cancel()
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
