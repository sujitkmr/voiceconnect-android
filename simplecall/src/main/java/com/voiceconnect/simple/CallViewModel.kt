package com.voiceconnect.simple

import android.app.Application
import android.content.Context
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.voiceconnect.core.call.CallEffect
import com.voiceconnect.core.call.CallPhase
import com.voiceconnect.core.call.CallSignal
import com.voiceconnect.core.call.CallState
import com.voiceconnect.core.call.OneToOneCall
import com.voiceconnect.core.call.Person
import com.voiceconnect.core.profile.Avatars
import com.voiceconnect.core.profile.Gender
import com.voiceconnect.core.profile.Onboarding
import com.voiceconnect.core.profile.Profile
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

enum class Connection { CONNECTING, ONLINE, RECONNECTING, FAILED }

data class UiState(
    val myId: String,
    val myName: String,
    val profile: Profile,
    val takingCalls: Boolean,
    val appId: String,
    val connection: Connection = Connection.CONNECTING,
    val error: String? = null,
    val people: List<Person> = emptyList(),
    val call: CallState = CallState(),
    val voiceConnected: Boolean = false,
    val seconds: Int = 0,
    val muted: Boolean = false,
    val speaker: Boolean = false,
)

/** Test hooks: CI gives each run its own room and a shorter ring time. */
object SimpleCallConfig {
    @Volatile var room: String = "vc-1to1-room"
    @Volatile var ringTimeoutMs: Long = 30_000
    /** CI only: tests can sign tokens themselves when no token server is deployed. Null = the token server. */
    @Volatile var tokens: Tokens? = null
}

/**
 * One shared room, no accounts:
 * - Identity: a random ID made the first time the app opens.
 * - Presence: every phone joins the room on Agora Signaling and publishes {name, avail, busy}.
 * - Calls: short messages sent straight to the other phone's ID ([OneToOneCall] decides what they mean).
 * - Voice: both phones join the same Agora Voice channel named after the call.
 */
class CallViewModel(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("simplecall", Context.MODE_PRIVATE)
    private val myId: String = prefs.getString("uuid", null)
        ?: UUID.randomUUID().toString().replace("-", "").also { prefs.edit().putString("uuid", it).apply() }

    private val _state = MutableStateFlow(
        UiState(
            myId = myId,
            myName = prefs.getString("name", null) ?: Person.defaultName(myId),
            profile = loadProfile(),
            takingCalls = prefs.getBoolean("takingCalls", true),
            appId = prefs.getString("appId", null)?.takeIf { it.isNotBlank() } ?: BuildConfig.AGORA_APP_ID,
        ),
    )
    val state: StateFlow<UiState> = _state

    private val machine = OneToOneCall(
        myId = myId,
        myName = { _state.value.myName },
        newCallId = { UUID.randomUUID().toString().replace("-", "").take(12) },
        ringTimeoutMs = SimpleCallConfig.ringTimeoutMs,
    )

    private var rtm: RtmClient? = null
    private var rtc: RtcEngine? = null
    private var inCall = false
    private var timeoutJob: Job? = null
    private var voiceJob: Job? = null
    private var timerJob: Job? = null
    private var endedJob: Job? = null
    private var refreshJob: Job? = null
    private var ringback: ToneGenerator? = null
    private var ringtone: Ringtone? = null

    /** People seen in the room right now, with their published state. */
    private val online = LinkedHashMap<String, Map<String, String>>()
    /** Everyone this phone has ever seen, so they show as Offline when they aren't here. */
    private val known = LinkedHashMap<String, String>().apply {
        prefs.getString("known", "").orEmpty().lines().forEach { l ->
            val parts = l.split('\t')
            if (parts.size >= 2) put(parts[0], parts[1])
        }
    }
    /** Last avatar each known person used, so offline cards still show it. */
    private val knownAvatars = HashMap<String, String>().apply {
        prefs.getString("known", "").orEmpty().lines().forEach { l ->
            val parts = l.split('\t')
            if (parts.size >= 3) Avatars.safe(parts[2])?.let { put(parts[0], it) }
        }
    }

    // ---------- Profile and onboarding (kept on this phone; shared live with the other phone) ----------

    private fun loadProfile() = Profile(
        phone = prefs.getString("p_phone", null),
        gender = Gender.of(prefs.getString("p_gender", null)),
        name = prefs.getString("p_name", null) ?: prefs.getString("name", null)?.let { Onboarding.validName(it) },
        avatar = Avatars.safe(prefs.getString("p_avatar", null)),
        languages = prefs.getString("p_langs", "").orEmpty().split(',').filter { it in Onboarding.languages },
        faceChecked = prefs.getBoolean("p_face", false),
        pledged = prefs.getBoolean("p_pledged", false),
    )

    /** Every onboarding screen saves straight away, so the app resumes where it stopped and never repeats. */
    /** Phone OTP shows only when this build has a sign-in service (Firebase) set up. */
    val otp: Boolean get() = PhoneLogin.enabled

    fun updateProfile(p: Profile) {
        val wasDone = Onboarding.done(_state.value.profile, otp)
        prefs.edit()
            .putString("p_phone", p.phone)
            .putString("p_gender", p.gender?.code)
            .putString("p_name", p.name)
            .putString("p_avatar", p.avatar)
            .putString("p_langs", p.languages.joinToString(","))
            .putBoolean("p_face", p.faceChecked)
            .putBoolean("p_pledged", p.pledged)
            .apply { p.name?.let { putString("name", it) } }
            .apply()
        _state.update { it.copy(profile = p, myName = p.name ?: it.myName) }
        val done = Onboarding.done(p, otp)
        if (done && !wasDone) { log("Onboarding finished (${p.gender})"); if (rtm == null) connect() }
        else if (done) publishMyState()
    }

    fun onboardingBack() = updateProfile(Onboarding.back(_state.value.profile, otp))

    fun setAvatar(id: String) {
        val p = _state.value.profile
        if (Avatars.belongsTo(id, p.gender)) updateProfile(p.copy(avatar = id))
    }

    // ---------- You ----------

    fun setMyName(v: String) {
        val name = Onboarding.validName(v) ?: return
        updateProfile(_state.value.profile.copy(name = name))
    }

    fun setTakingCalls(on: Boolean) {
        prefs.edit().putBoolean("takingCalls", on).apply()
        _state.update { it.copy(takingCalls = on) }
        publishMyState()
    }

    /** Only shown when the connection fails: lets the person retry, or use another App ID. */
    fun retry(appId: String) {
        val id = appId.trim()
        if (id.isNotEmpty()) {
            prefs.edit().putString("appId", id).apply()
            _state.update { it.copy(appId = id) }
        }
        releaseRtm()
        connect()
    }

    // ---------- Presence (Agora Signaling) ----------

    private val listener = object : RtmEventListener {
        override fun onPresenceEvent(event: PresenceEvent) {
            viewModelScope.launch { onPresence(event) }
        }

        override fun onMessageEvent(event: MessageEvent) {
            val text = when (val d = event.message.data) { is String -> d; is ByteArray -> String(d); else -> return }
            val from = event.publisherId ?: return
            viewModelScope.launch {
                val signal = CallSignal.decode(text) ?: return@launch
                log("got ${text.substringBefore('|')} from ${from.take(6)}")
                apply(machine.onSignal(from, signal, nameOf(from)))
            }
        }

        override fun onTokenPrivilegeWillExpire(channelName: String?) {
            if (!tokens.enabled) return
            viewModelScope.launch {
                val t = runCatching { tokens.rtm(myId).token }.getOrElse { log("Token renew failed: ${it.message}"); return@launch }
                rtm?.renewToken(t, object : ResultCallback<Void> {
                    override fun onSuccess(p0: Void?) { log("Signaling token renewed") }
                    override fun onFailure(e: ErrorInfo?) { log("Token renew failed: ${e?.errorCode}") }
                })
            }
        }

        override fun onConnectionStateChanged(channelName: String?, state: RtmConstants.RtmConnectionState?, reason: RtmConstants.RtmConnectionChangeReason?) {
            log("Signaling: $state ($reason)")
            viewModelScope.launch {
                when (state) {
                    RtmConstants.RtmConnectionState.CONNECTED -> if (_state.value.connection == Connection.RECONNECTING) {
                        _state.update { it.copy(connection = Connection.ONLINE) }
                        publishMyState()
                        whoNow()
                    }
                    RtmConstants.RtmConnectionState.RECONNECTING, RtmConstants.RtmConnectionState.DISCONNECTED ->
                        if (_state.value.connection == Connection.ONLINE) _state.update { it.copy(connection = Connection.RECONNECTING) }
                    else -> Unit
                }
            }
        }
    }

    private fun connect() {
        val appId = _state.value.appId
        _state.update { it.copy(connection = Connection.CONNECTING, error = null) }
        if (appId.length < 20) { failConnect("This app has no Agora App ID yet."); return }
        try {
            val client = RtmClient.create(RtmConfig.Builder(appId, myId).eventListener(listener).presenceTimeout(10).build())
            rtm = client
            if (tokens.enabled) {
                // Project with tokens: the token server signs them; the certificate never reaches the phone.
                viewModelScope.launch {
                    val t = runCatching { tokens.rtm(myId).token }.getOrElse {
                        failConnect("token server: ${it.message}"); return@launch
                    }
                    if (rtm === client) login(client, t) { ok -> if (ok) joinRoom() else failConnect(lastError) }
                }
            } else {
                // Testing-mode projects accept the App ID or an empty string as the token.
                login(client, appId) { ok -> if (ok) joinRoom() else login(client, "") { ok2 -> if (ok2) joinRoom() else failConnect(lastError) } }
            }
        } catch (t: Throwable) {
            failConnect("Couldn't start: ${t.message}")
        }
    }

    private var lastError = ""
    /** Agora tokens come from the token server (keeps the App Certificate off the phone). */
    private val tokens: Tokens = SimpleCallConfig.tokens ?: TokenServer(BuildConfig.TOKEN_SERVER_URL)

    private fun login(client: RtmClient, token: String, done: (Boolean) -> Unit) {
        client.login(token, object : ResultCallback<Void> {
            override fun onSuccess(p0: Void?) { log("Signaling login OK"); viewModelScope.launch { done(true) } }
            override fun onFailure(e: ErrorInfo?) {
                lastError = "${e?.errorCode} ${e?.errorReason}"
                log("Signaling login failed: $lastError")
                viewModelScope.launch { done(false) }
            }
        })
    }

    private fun failConnect(why: String) {
        log("ERROR: $why")
        releaseRtm()
        _state.update {
            it.copy(
                connection = Connection.FAILED,
                error = when {
                    why.startsWith("token server") ->
                        "Can't get a sign-in token ($why). Check your internet and tap Try again."
                    why.contains("TOKEN", ignoreCase = true) && !tokens.enabled ->
                        "This Agora project needs tokens, and this app has no token server set up."
                    why.contains("TOKEN", ignoreCase = true) ->
                        "Agora didn't accept the token. The token server and the app must use the same Agora project."
                    else -> "Can't reach the calling service ($why). Check your internet and tap Try again."
                },
            )
        }
    }

    private fun joinRoom() {
        val client = rtm ?: return
        val opts = SubscribeOptions().apply { setWithMessage(true); setWithPresence(true) }
        client.subscribe(SimpleCallConfig.room, opts, object : ResultCallback<Void> {
            override fun onSuccess(p0: Void?) {
                log("Joined room ${SimpleCallConfig.room}")
                viewModelScope.launch {
                    _state.update { it.copy(connection = Connection.ONLINE, error = null) }
                    publishMyState()
                    startRefresh()
                }
            }
            override fun onFailure(e: ErrorInfo?) {
                viewModelScope.launch { failConnect("room: ${e?.errorCode} ${e?.errorReason}") }
            }
        })
    }

    private fun publishMyState() {
        val s = _state.value
        rtm?.presence?.setState(
            SimpleCallConfig.room, RtmConstants.RtmChannelType.MESSAGE,
            Person.state(s.myName, s.takingCalls, inCall, s.profile.avatar, s.profile.gender, s.profile.languages),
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
            while (isActive) { whoNow(); delay(8_000) }
        }
    }

    private fun whoNow() {
        rtm?.presence?.whoNow(
            SimpleCallConfig.room, RtmConstants.RtmChannelType.MESSAGE, PresenceOptions(true, true),
            object : ResultCallback<WhoNowResult> {
                override fun onSuccess(r: WhoNowResult?) {
                    val list = r?.userStateList.orEmpty()
                    viewModelScope.launch {
                        val here = list.mapNotNull { it.userId }.toSet()
                        (online.keys - here).forEach { gone(it) }
                        list.forEach { u -> seen(u.userId, u.states) }
                        publishPeople()
                    }
                }
                override fun onFailure(e: ErrorInfo?) { log("whoNow failed: ${e?.errorCode}") }
            },
        )
    }

    private fun onPresence(e: PresenceEvent) {
        when (e.eventType) {
            RtmConstants.RtmPresenceEventType.SNAPSHOT -> {
                val list = e.snapshot?.userStateList.orEmpty()
                val here = list.mapNotNull { it.userId }.toSet()
                (online.keys - here).forEach { gone(it) }
                list.forEach { seen(it.userId, it.states) }
            }
            RtmConstants.RtmPresenceEventType.REMOTE_JOIN,
            RtmConstants.RtmPresenceEventType.REMOTE_STATE_CHANGED -> seen(e.publisherId, e.stateItems)
            RtmConstants.RtmPresenceEventType.REMOTE_LEAVE,
            RtmConstants.RtmPresenceEventType.REMOTE_TIMEOUT -> e.publisherId?.let { gone(it) }
            RtmConstants.RtmPresenceEventType.INTERVAL -> whoNow()
            else -> Unit
        }
        publishPeople()
    }

    private fun seen(id: String?, states: Map<String, String>?) {
        if (id == null || id == myId) return
        val merged = (online[id].orEmpty()) + states.orEmpty()
        online[id] = merged
        val name = merged["name"]?.takeIf { it.isNotBlank() }
        val av = Avatars.safe(merged["av"])
        if (name != null && (known[id] != name || knownAvatars[id] != av)) {
            known.remove(id); known[id] = name
            if (av != null) knownAvatars[id] = av else knownAvatars.remove(id)
            while (known.size > 10) known.remove(known.keys.first())
            prefs.edit().putString("known", known.entries.joinToString("\n") { "${it.key}\t${it.value}\t${knownAvatars[it.key].orEmpty()}" }).apply()
        }
    }

    private fun gone(id: String) {
        if (online.remove(id) != null) log("${nameOf(id)} went offline")
        apply(machine.onPeerOffline(id))
    }

    private fun nameOf(id: String) = online[id]?.get("name")?.takeIf { it.isNotBlank() } ?: known[id] ?: Person.defaultName(id)

    private fun publishPeople() {
        val people = (known.keys + online.keys).distinct().map { id ->
            online[id]?.let { Person.fromState(id, it, nameOf(id)) }
                ?: Person(id, nameOf(id), online = false, takingCalls = false, inCall = false, avatar = knownAvatars[id])
        }.sortedWith(Person.order)
        _state.update { it.copy(people = people) }
    }

    // ---------- Calls ----------

    fun call(person: Person) {
        if (!person.canCall || _state.value.connection != Connection.ONLINE) return
        apply(machine.dial(person.id, person.name))
    }

    fun accept() = apply(machine.accept())
    fun decline() = apply(machine.decline())
    fun hangUp() = apply(machine.hangUp())

    private fun apply(effects: List<CallEffect>) {
        val before = _state.value.call.phase
        effects.forEach { e ->
            when (e) {
                is CallEffect.Send -> send(e.to, e.signal)
                CallEffect.StartRingback -> startRingback()
                CallEffect.StartRingtone -> startRingtone()
                CallEffect.StopTones -> stopTones()
                is CallEffect.StartTimeout -> {
                    timeoutJob?.cancel()
                    timeoutJob = viewModelScope.launch { delay(e.ms); apply(machine.onTimeout()) }
                }
                CallEffect.CancelTimeout -> timeoutJob?.cancel()
                is CallEffect.JoinVoice -> joinVoice(e.channel)
                CallEffect.LeaveVoice -> leaveVoice()
                is CallEffect.SetBusy -> { inCall = e.busy; publishMyState() }
            }
        }
        val call = machine.state
        _state.update { it.copy(call = call) }
        if (call.phase != before && call.phase == CallPhase.ENDED) {
            log(call.endText)
            endedJob?.cancel()
            endedJob = viewModelScope.launch {
                delay(2_500)
                machine.dismissEnded()
                _state.update { it.copy(call = machine.state) }
            }
        }
    }

    private fun send(to: String, signal: CallSignal) {
        val opts = PublishOptions().apply { setChannelType(RtmConstants.RtmChannelType.USER) }
        rtm?.publish(to, signal.encode(), opts, object : ResultCallback<Void> {
            override fun onSuccess(p0: Void?) { log("sent ${signal.encode().substringBefore('|')}") }
            override fun onFailure(e: ErrorInfo?) {
                log("send failed: ${e?.errorCode} ${e?.errorReason}")
                // If the invite can't be delivered, the other phone isn't reachable any more.
                if (signal is CallSignal.Invite) viewModelScope.launch { apply(machine.onPeerOffline(to)) }
            }
        })
    }

    // ---------- Voice (Agora RTC) ----------

    private val rtcHandler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) { log("Voice room joined") }
        override fun onUserJoined(uid: Int, elapsed: Int) {
            viewModelScope.launch {
                log("Voice connected")
                voiceJob?.cancel()
                // Keep the mic on if the screen turns off. Started only once the call is really up.
                CallKeepAliveService.start(getApplication(), machine.state.peerName)
                _state.update { it.copy(voiceConnected = true, seconds = 0) }
                startTimer()
                beep()
            }
        }
        override fun onUserOffline(uid: Int, reason: Int) {
            viewModelScope.launch {
                // Usually their "end" message arrives first; if not, close the call ourselves.
                val call = machine.state
                delay(1_500)
                if (machine.state.phase == CallPhase.CONNECTED && machine.state.callId == call.callId) {
                    apply(machine.onSignal(call.peerId!!, CallSignal.End(call.callId!!)))
                }
            }
        }
        override fun onError(err: Int) { log("Voice error $err") }
    }

    private fun joinVoice(channel: String) {
        _state.update { it.copy(voiceConnected = false, seconds = 0, muted = false, speaker = false) }
        voiceJob?.cancel()
        voiceJob = viewModelScope.launch { delay(25_000); if (!_state.value.voiceConnected) apply(machine.onVoiceFailed()) }
        try {
            val e: RtcEngine = rtc ?: createRtc() ?: run {
                log("Voice engine could not start (RtcEngine.create returned null)")
                apply(machine.onVoiceFailed())
                return
            }
            e.enableAudio()
            e.disableVideo()
            e.setDefaultAudioRoutetoSpeakerphone(false)
            val options = ChannelMediaOptions().apply {
                channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                publishMicrophoneTrack = true
                autoSubscribeAudio = true
            }
            val callId = machine.state.callId
            viewModelScope.launch {
                val token = if (!tokens.enabled) null else runCatching { tokens.rtc(channel).token }.getOrElse {
                    log("Voice token failed: ${it.message}")
                    if (machine.state.callId == callId) apply(machine.onVoiceFailed())
                    return@launch
                }
                if (machine.state.callId != callId || machine.state.phase != CallPhase.CONNECTED) return@launch
                val rc = e.joinChannel(token, channel, 0, options)
                if (rc < 0) { log("joinChannel failed $rc"); apply(machine.onVoiceFailed()) }
            }
        } catch (t: Throwable) {
            log("Voice start failed: ${t.message}")
            apply(machine.onVoiceFailed())
        }
    }

    private fun createRtc(): RtcEngine? {
        val config = RtcEngineConfig().apply {
            mContext = getApplication()
            mAppId = _state.value.appId
            mEventHandler = rtcHandler
            mChannelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
        }
        // RtcEngine.create returns null (instead of throwing) when its native libraries fail to load.
        return (RtcEngine.create(config) as RtcEngine?).also { rtc = it }
    }

    private fun leaveVoice() {
        voiceJob?.cancel()
        timerJob?.cancel()
        rtc?.leaveChannel()
        CallKeepAliveService.stop(getApplication())
        _state.update { it.copy(voiceConnected = false, muted = false, speaker = false) }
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

    // ---------- Sounds ----------

    private fun startRingback() {
        stopTones()
        ringback = runCatching { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 80).also { it.startTone(ToneGenerator.TONE_SUP_RINGTONE) } }.getOrNull()
    }

    private fun startRingtone() {
        stopTones()
        ringtone = runCatching {
            RingtoneManager.getRingtone(getApplication(), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.also {
                if (android.os.Build.VERSION.SDK_INT >= 28) it.isLooping = true
                it.play()
            }
        }.getOrNull()
        runCatching {
            getApplication<Application>().getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 800), 0))
        }
    }

    private fun stopTones() {
        ringback?.release(); ringback = null
        runCatching { ringtone?.stop() }; ringtone = null
        runCatching { getApplication<Application>().getSystemService(Vibrator::class.java)?.cancel() }
    }

    private fun beep() {
        runCatching {
            val t = ToneGenerator(AudioManager.STREAM_VOICE_CALL, 60)
            t.startTone(ToneGenerator.TONE_PROP_BEEP, 150)
            viewModelScope.launch { delay(400); t.release() }
        }
    }

    private fun releaseRtm() {
        refreshJob?.cancel()
        val c = rtm ?: return
        rtm = null
        runCatching {
            c.logout(object : ResultCallback<Void> {
                override fun onSuccess(p0: Void?) = Unit
                override fun onFailure(e: ErrorInfo?) = Unit
            })
            RtmClient.release()
        }
        online.clear()
        publishPeople()
    }

    private fun log(line: String) { Log.i(TAG, line) }

    override fun onCleared() {
        if (machine.state.active) machine.hangUp().filterIsInstance<CallEffect.Send>().forEach { send(it.to, it.signal) }
        stopTones()
        leaveVoice()
        rtc?.let { RtcEngine.destroy() }
        rtc = null
        releaseRtm()
    }

    // Last in the class: properties are set up in order, so connect only after the listeners above exist.
    init {
        publishPeople()
        // Nobody shows up to others until their profile is finished.
        if (Onboarding.done(_state.value.profile, otp)) connect()
    }

    private companion object { const val TAG = "SimpleCall" }
}
