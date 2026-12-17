package com.voiceconnect.calltest

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import io.agora.rtm.ErrorInfo
import io.agora.rtm.MessageEvent
import io.agora.rtm.PresenceEvent
import io.agora.rtm.PresenceOptions
import io.agora.rtm.PublishOptions
import io.agora.rtm.ResultCallback
import io.agora.rtm.RtmClient
import io.agora.rtm.RtmConfig
import io.agora.rtm.RtmConstants
import io.agora.rtm.RtmEventListener
import io.agora.rtm.SubscribeOptions
import io.agora.rtm.WhoNowResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

enum class Role(val label: String) { SPEAKER("Speaker"), LISTENER("Listener") }

data class Peer(val id: String, val name: String, val role: Role?, val busy: Boolean)

enum class Phase { SETUP, CONNECTING, ONLINE, CALLING, INCOMING, IN_CALL }

data class UiState(
    val myId: String = "",
    val name: String = "",
    val role: Role = Role.SPEAKER,
    val appId: String = "",
    val phase: Phase = Phase.SETUP,
    val peers: List<Peer> = emptyList(),
    val status: String = "",
    val error: String? = null,
    val peerName: String = "",
    val voiceConnected: Boolean = false,
    val seconds: Int = 0,
    val muted: Boolean = false,
    val speaker: Boolean = false,
    val log: List<String> = emptyList(),
)

/** Lobby channel; tests use a fresh name per run so two runs never meet. */
object CallTestConfig { @Volatile var lobby: String = "vc-lobby" }

/**
 * App-to-app calling without a server:
 * - Identity: a UUID made on first launch (per install).
 * - Presence: everyone joins one Agora Signaling channel ("lobby") and publishes {role, name, busy}.
 * - Call setup: short text messages sent straight to the other user's ID (invite / accept / decline / cancel / end).
 * - Voice: both join the same Agora RTC channel named after the call.
 */
class CallTestViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("calltest", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        UiState(
            myId = prefs.getString("uuid", null) ?: UUID.randomUUID().toString().replace("-", "").also { prefs.edit().putString("uuid", it).apply() },
            name = prefs.getString("name", "").orEmpty(),
            role = runCatching { Role.valueOf(prefs.getString("role", "SPEAKER")!!) }.getOrDefault(Role.SPEAKER),
            appId = prefs.getString("appId", null) ?: BuildConfig.AGORA_APP_ID,
        ),
    )
    val state: StateFlow<UiState> = _state

    private var rtm: RtmClient? = null
    private var rtc: RtcEngine? = null
    private var callId: String? = null
    private var peerId: String? = null
    private var ringJob: Job? = null
    private var timerJob: Job? = null
    private var refreshJob: Job? = null
    private var ringback: ToneGenerator? = null
    private var ringtone: Ringtone? = null
    private val peers = LinkedHashMap<String, Peer>()

    fun setName(v: String) = _state.update { it.copy(name = v.take(20)) }
    fun setRole(r: Role) = _state.update { it.copy(role = r) }
    fun setAppId(v: String) = _state.update { it.copy(appId = v.trim()) }

    private fun log(line: String) {
        Log.i(TAG, line)
        _state.update { it.copy(log = (listOf(line) + it.log).take(30)) }
    }

    private fun fail(msg: String) {
        log("ERROR: $msg")
        _state.update { it.copy(error = msg) }
    }

    // ---------- Presence (Agora Signaling) ----------

    private val listener = object : RtmEventListener {
        override fun onPresenceEvent(event: PresenceEvent) {
            viewModelScope.launch { onPresence(event) }
        }

        override fun onMessageEvent(event: MessageEvent) {
            val data = event.message.data
            val text = when (data) { is String -> data; is ByteArray -> String(data); else -> return }
            viewModelScope.launch { onMessage(event.publisherId, text) }
        }

        override fun onConnectionStateChanged(channelName: String?, state: RtmConstants.RtmConnectionState?, reason: RtmConstants.RtmConnectionChangeReason?) {
            log("Signaling: $state ($reason)")
        }
    }

    fun goOnline() {
        val s = _state.value
        if (s.name.isBlank()) { fail("Enter your name"); return }
        if (s.appId.length < 20) { fail("Enter the Agora App ID"); return }
        prefs.edit().putString("name", s.name).putString("role", s.role.name).putString("appId", s.appId).apply()
        _state.update { it.copy(phase = Phase.CONNECTING, error = null, status = "Connecting…") }
        try {
            val config = RtmConfig.Builder(s.appId, s.myId).eventListener(listener).presenceTimeout(10).build()
            val client = RtmClient.create(config)
            rtm = client
            login(client, s.appId) { ok ->
                if (!ok) {
                    login(client, "") { ok2 -> if (ok2) afterLogin() else loginFailed() }
                } else afterLogin()
            }
        } catch (t: Throwable) {
            fail("Couldn't start Signaling: ${t.message}")
            _state.update { it.copy(phase = Phase.SETUP) }
        }
    }

    private var lastLoginError = ""

    private fun login(client: RtmClient, token: String, done: (Boolean) -> Unit) {
        client.login(token, object : ResultCallback<Void> {
            override fun onSuccess(p0: Void?) { log("Signaling login OK"); viewModelScope.launch { done(true) } }
            override fun onFailure(e: ErrorInfo?) {
                lastLoginError = "${e?.errorCode} ${e?.errorReason}"
                log("Signaling login failed: $lastLoginError")
                viewModelScope.launch { done(false) }
            }
        })
    }

    private fun loginFailed() {
        fail(
            "Agora Signaling refused the login ($lastLoginError). Check that the Agora project is in \"Testing mode: APP ID\" " +
                "(no certificate) and that Signaling is enabled for it.",
        )
        releaseRtm()
        _state.update { it.copy(phase = Phase.SETUP, status = "") }
    }

    private fun afterLogin() {
        val client = rtm ?: return
        val opts = SubscribeOptions().apply { setWithMessage(true); setWithPresence(true) }
        client.subscribe(CallTestConfig.lobby, opts, object : ResultCallback<Void> {
            override fun onSuccess(p0: Void?) {
                log("Joined lobby ${CallTestConfig.lobby}")
                viewModelScope.launch {
                    publishMyState(busy = false)
                    _state.update { it.copy(phase = Phase.ONLINE, status = "You're online as ${it.role.label}") }
                    startRefresh()
                }
            }
            override fun onFailure(e: ErrorInfo?) {
                viewModelScope.launch {
                    fail("Couldn't join the lobby: ${e?.errorCode} ${e?.errorReason}. Is Signaling enabled for this Agora project?")
                    releaseRtm()
                    _state.update { it.copy(phase = Phase.SETUP) }
                }
            }
        })
    }

    private fun publishMyState(busy: Boolean) {
        val s = _state.value
        rtm?.presence?.setState(
            CallTestConfig.lobby, RtmConstants.RtmChannelType.MESSAGE,
            mapOf("role" to s.role.name, "name" to s.name, "busy" to if (busy) "1" else "0"),
            object : ResultCallback<Void> {
                override fun onSuccess(p0: Void?) = Unit
                override fun onFailure(e: ErrorInfo?) { log("setState failed: ${e?.errorCode}") }
            },
        )
    }

    /** Presence events can be missed while reconnecting, so also ask "who is here" every 8 seconds. */
    private fun startRefresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            while (isActive) {
                whoNow()
                delay(8_000)
            }
        }
    }

    private fun whoNow() {
        rtm?.presence?.whoNow(
            CallTestConfig.lobby, RtmConstants.RtmChannelType.MESSAGE, PresenceOptions(true, true),
            object : ResultCallback<WhoNowResult> {
                override fun onSuccess(r: WhoNowResult?) {
                    val list = r?.userStateList.orEmpty()
                    viewModelScope.launch {
                        val seen = list.map { it.userId }.toSet()
                        peers.keys.retainAll(seen)
                        list.forEach { u -> upsert(u.userId, u.states) }
                        publishPeers()
                    }
                }
                override fun onFailure(e: ErrorInfo?) { log("whoNow failed: ${e?.errorCode}") }
            },
        )
    }

    private fun upsert(id: String?, states: Map<String, String>?) {
        if (id == null || id == _state.value.myId) return
        val st = states.orEmpty()
        val old = peers[id]
        peers[id] = Peer(
            id = id,
            name = st["name"] ?: old?.name ?: id.take(6),
            role = st["role"]?.let { r -> runCatching { Role.valueOf(r) }.getOrNull() } ?: old?.role,
            busy = st["busy"]?.let { it == "1" } ?: old?.busy ?: false,
        )
    }

    private fun publishPeers() = _state.update { it.copy(peers = peers.values.toList()) }

    private fun onPresence(e: PresenceEvent) {
        when (e.eventType) {
            RtmConstants.RtmPresenceEventType.SNAPSHOT -> {
                peers.clear()
                e.snapshot?.userStateList?.forEach { upsert(it.userId, it.states) }
            }
            RtmConstants.RtmPresenceEventType.REMOTE_JOIN -> { upsert(e.publisherId, e.stateItems); log("${e.publisherId?.take(6)} joined") }
            RtmConstants.RtmPresenceEventType.REMOTE_STATE_CHANGED -> upsert(e.publisherId, e.stateItems)
            RtmConstants.RtmPresenceEventType.REMOTE_LEAVE, RtmConstants.RtmPresenceEventType.REMOTE_TIMEOUT -> {
                val p = peers.remove(e.publisherId)
                log("${p?.name ?: e.publisherId?.take(6)} went offline")
                if (e.publisherId == peerId && _state.value.phase in setOf(Phase.CALLING, Phase.INCOMING, Phase.IN_CALL)) endCall("They went offline", notify = false)
            }
            RtmConstants.RtmPresenceEventType.INTERVAL -> whoNow()
            else -> Unit
        }
        publishPeers()
    }

    private fun send(to: String, text: String) {
        val opts = PublishOptions().apply { setChannelType(RtmConstants.RtmChannelType.USER) }
        rtm?.publish(to, text, opts, object : ResultCallback<Void> {
            override fun onSuccess(p0: Void?) { log("sent ${text.substringBefore('|')}") }
            override fun onFailure(e: ErrorInfo?) { viewModelScope.launch { fail("Couldn't reach them: ${e?.errorCode} ${e?.errorReason}") } }
        })
    }

    // ---------- Call setup ----------

    fun call(peer: Peer) {
        if (_state.value.phase != Phase.ONLINE) return
        val id = UUID.randomUUID().toString().replace("-", "").take(10)
        callId = id
        peerId = peer.id
        _state.update { it.copy(phase = Phase.CALLING, peerName = peer.name, status = "Calling ${peer.name}…", error = null, voiceConnected = false, seconds = 0) }
        publishMyState(busy = true)
        send(peer.id, "invite|$id|${_state.value.name}")
        startRingback()
        ringJob?.cancel()
        ringJob = viewModelScope.launch {
            delay(45_000)
            if (_state.value.phase == Phase.CALLING) {
                send(peer.id, "cancel|$id")
                endCall("No answer", notify = false)
            }
        }
    }

    private fun onMessage(from: String?, text: String) {
        if (from == null) return
        val parts = text.split("|")
        val type = parts.getOrNull(0) ?: return
        val id = parts.getOrNull(1) ?: return
        log("got $type from ${from.take(6)}")
        when (type) {
            "invite" -> {
                if (_state.value.phase != Phase.ONLINE) { send(from, "decline|$id"); return }
                callId = id
                peerId = from
                val name = parts.getOrNull(2) ?: peers[from]?.name ?: "Someone"
                _state.update { it.copy(phase = Phase.INCOMING, peerName = name, status = "$name is calling", error = null, voiceConnected = false, seconds = 0) }
                publishMyState(busy = true)
                startRingtone()
            }
            "accept" -> if (id == callId && _state.value.phase == Phase.CALLING) {
                ringJob?.cancel()
                stopTones()
                _state.update { it.copy(phase = Phase.IN_CALL, status = "Connecting voice…") }
                joinVoice(id)
            }
            "decline" -> if (id == callId) endCall("${_state.value.peerName} declined", notify = false)
            "cancel" -> if (id == callId && _state.value.phase == Phase.INCOMING) endCall("Missed call from ${_state.value.peerName}", notify = false)
            "end" -> if (id == callId) endCall("${_state.value.peerName} hung up", notify = false)
        }
    }

    fun accept() {
        val id = callId ?: return
        val to = peerId ?: return
        if (_state.value.phase != Phase.INCOMING) return
        stopTones()
        send(to, "accept|$id")
        _state.update { it.copy(phase = Phase.IN_CALL, status = "Connecting voice…") }
        joinVoice(id)
    }

    fun decline() {
        val id = callId ?: return
        peerId?.let { send(it, "decline|$id") }
        endCall("Declined", notify = false)
    }

    fun hangUp() {
        val id = callId ?: return
        if (_state.value.phase == Phase.CALLING) peerId?.let { send(it, "cancel|$id") }
        endCall("Call ended", notify = true)
    }

    private fun endCall(why: String, notify: Boolean) {
        val id = callId
        if (notify && id != null && _state.value.phase == Phase.IN_CALL) peerId?.let { send(it, "end|$id") }
        ringJob?.cancel()
        timerJob?.cancel()
        stopTones()
        leaveVoice()
        callId = null
        peerId = null
        log(why)
        _state.update { it.copy(phase = Phase.ONLINE, status = why, voiceConnected = false, muted = false, speaker = false) }
        publishMyState(busy = false)
    }

    // ---------- Voice (Agora RTC) ----------

    private val rtcHandler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            viewModelScope.launch { log("Voice room joined"); _state.update { it.copy(status = "Waiting for ${it.peerName}'s voice…") } }
        }
        override fun onUserJoined(uid: Int, elapsed: Int) {
            viewModelScope.launch {
                log("Voice connected")
                _state.update { it.copy(voiceConnected = true, status = "Voice connected") }
                startTimer()
            }
        }
        override fun onUserOffline(uid: Int, reason: Int) {
            viewModelScope.launch { if (_state.value.phase == Phase.IN_CALL) endCall("${_state.value.peerName} left", notify = false) }
        }
        override fun onError(err: Int) {
            viewModelScope.launch {
                log("Voice error $err")
                if (err == 101 || err == 109 || err == 110) fail("Voice refused (error $err): this Agora project needs a token. Use a Testing-mode App ID.")
            }
        }
    }

    private fun joinVoice(id: String) {
        try {
            val e = RtcEngine.create(
                RtcEngineConfig().apply {
                    mContext = getApplication()
                    mAppId = _state.value.appId
                    mEventHandler = rtcHandler
                    mChannelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                },
            )
            rtc = e
            e.enableAudio()
            e.disableVideo()
            e.setDefaultAudioRoutetoSpeakerphone(false)
            val options = ChannelMediaOptions().apply {
                channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                publishMicrophoneTrack = true
                autoSubscribeAudio = true
            }
            val rc = e.joinChannel(null, "vccall$id", 0, options)
            if (rc < 0) fail("Couldn't join voice (code $rc)")
        } catch (t: Throwable) {
            fail("Couldn't start voice: ${t.message}")
        }
    }

    private fun leaveVoice() {
        rtc?.let {
            it.leaveChannel()
            RtcEngine.destroy()
        }
        rtc = null
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) { delay(1000); _state.update { it.copy(seconds = it.seconds + 1) } }
        }
    }

    fun toggleMute() {
        val m = !_state.value.muted
        rtc?.muteLocalAudioStream(m)
        _state.update { it.copy(muted = m) }
    }

    fun toggleSpeaker() {
        val s = !_state.value.speaker
        rtc?.setEnableSpeakerphone(s)
        _state.update { it.copy(speaker = s) }
    }

    // ---------- Tones ----------

    private fun startRingback() {
        ringback = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80).also { it.startTone(ToneGenerator.TONE_SUP_RINGTONE) } }.getOrNull()
    }

    private fun startRingtone() {
        ringtone = runCatching {
            RingtoneManager.getRingtone(getApplication(), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.also { it.play() }
        }.getOrNull()
    }

    private fun stopTones() {
        ringback?.release(); ringback = null
        runCatching { ringtone?.stop() }; ringtone = null
    }

    fun goOffline() {
        if (_state.value.phase in setOf(Phase.CALLING, Phase.INCOMING, Phase.IN_CALL)) hangUp()
        refreshJob?.cancel()
        releaseRtm()
        peers.clear()
        _state.update { it.copy(phase = Phase.SETUP, peers = emptyList(), status = "Offline") }
    }

    private fun releaseRtm() {
        val c = rtm ?: return
        rtm = null
        runCatching {
            c.logout(object : ResultCallback<Void> {
                override fun onSuccess(p0: Void?) = Unit
                override fun onFailure(e: ErrorInfo?) = Unit
            })
            RtmClient.release()
        }
    }

    override fun onCleared() {
        stopTones()
        leaveVoice()
        releaseRtm()
    }

    private companion object { const val TAG = "CallTest" }
}
