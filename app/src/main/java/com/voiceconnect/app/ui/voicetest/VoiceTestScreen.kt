package com.voiceconnect.app.ui.voicetest

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.CallEnd
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.components.VcTextField
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.domain.RoomGuard
import com.voiceconnect.core.domain.VoiceRooms
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig

/**
 * Test-only: two phones enter the same private room code and talk over Agora with no server.
 * Uses the Agora App ID built into test APKs (AGORA_TEST_APP_ID). Works when the Agora project
 * has no certificate, or with a temporary token made in the Agora console for that room name.
 */
private class VoiceTestEngine(context: Context, appId: String, private val onStatus: (String, Boolean) -> Unit) {
    private val guard = RoomGuard()
    private val main = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var closed = false
    var onRoomFull: (() -> Unit)? = null

    private val handler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            guard.onSelfJoined(SystemClock.elapsedRealtime())
            onStatus("In the room. Waiting for the other phone…", false)
            // People already in the room are reported just after joining; then check it isn't full.
            main.postDelayed({ if (!closed && guard.roomWasFull()) onRoomFull?.invoke() }, RoomGuard.SETTLE_MS + 200)
        }
        override fun onUserJoined(uid: Int, elapsed: Int) {
            when (guard.onUserJoined(uid, SystemClock.elapsedRealtime())) {
                RoomGuard.Action.PARTNER -> onStatus("Connected. Talk now.", true)
                RoomGuard.Action.MUTE_EXTRA -> engine.muteRemoteAudioStream(uid, true) // a third phone is never heard
                RoomGuard.Action.IGNORE -> Unit
            }
        }
        override fun onUserOffline(uid: Int, reason: Int) {
            val wasPartner = uid == guard.partner
            guard.onUserLeft(uid)
            if (wasPartner) onStatus("The other phone left. Waiting…", false)
        }
        override fun onConnectionStateChanged(state: Int, reason: Int) {
            if (state == Constants.CONNECTION_STATE_FAILED) onStatus(reasonText(reason), false)
        }
        override fun onError(err: Int) {
            Log.w("VoiceTest", "Agora error $err")
            when (err) {
                109, 110 -> onStatus(TOKEN_NEEDED, false) // token expired / invalid token
                101 -> onStatus("Agora didn't accept the App ID.", false)
            }
        }
    }
    private val engine: RtcEngine = RtcEngine.create(
        RtcEngineConfig().apply {
            mContext = context.applicationContext
            mAppId = appId
            mEventHandler = handler
            mChannelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
        },
    ).apply {
        enableAudio()
        disableVideo()
    }

    fun join(code: String, token: String?): Boolean {
        val options = ChannelMediaOptions().apply {
            channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
            clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
            publishMicrophoneTrack = true
            autoSubscribeAudio = true
        }
        return engine.joinChannel(token?.takeIf { it.isNotBlank() }, VoiceRooms.channelFor(code), 0, options) >= 0
    }

    fun mute(on: Boolean) { engine.muteLocalAudioStream(on) }
    fun speaker(on: Boolean) { engine.setEnableSpeakerphone(on) }

    fun leave() {
        if (closed) return
        closed = true
        main.removeCallbacksAndMessages(null)
        engine.leaveChannel()
        RtcEngine.destroy()
    }

    private fun reasonText(reason: Int) = when (reason) {
        8, 9 -> TOKEN_NEEDED // invalid token, token expired
        6 -> "Agora didn't accept the App ID."
        else -> "Couldn't connect (reason $reason). Check the internet and try again."
    }

    companion object {
        const val TOKEN_NEEDED = "Agora needs a token. Paste a temporary token for this room, or use an Agora project in testing mode."
    }
}

@Composable
fun VoiceTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf<String?>(null) }
    var token by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var connected by remember { mutableStateOf(false) }
    var engine by remember { mutableStateOf<VoiceTestEngine?>(null) }
    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(true) }

    fun leave(message: String) {
        engine?.leave(); engine = null; connected = false; muted = false; status = message
    }

    fun start() {
        val e = runCatching {
            VoiceTestEngine(context, BuildConfig.AGORA_TEST_APP_ID) { s, c ->
                ContextCompat.getMainExecutor(context).execute { if (engine != null) { status = s; connected = c } }
            }
        }.getOrElse { status = "Couldn't start voice: ${it.message}"; return }
        e.onRoomFull = { leave("Room $code already has two people. Create a new room.") }
        e.speaker(speaker)
        if (e.join(code, token.trim())) { engine = e; status = "Joining room $code…" } else { e.leave(); status = "Couldn't join the room." }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else status = "Allow the microphone to test calls."
    }

    fun joinChecked() {
        codeError = VoiceRooms.codeError(code)
        if (codeError != null) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
        else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    DisposableEffect(Unit) { onDispose { engine?.leave() } }

    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Voice test", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoStrip(Icons.Outlined.Info, "For testing only. On one phone tap New room and share the 6-digit code. On the other phone type that code and tap Join. Each room holds two phones. No chips are used.")
            val inRoom = engine != null
            if (!inRoom) {
                OutlineButton("New room", { code = VoiceRooms.newCode(); codeError = null; status = "Share code $code with the other phone, then tap Join." }, icon = Icons.Outlined.MeetingRoom)
            }
            VcTextField(
                code, { code = VoiceRooms.cleanInput(it); codeError = null }, "Room code",
                leadingIcon = Icons.Outlined.MeetingRoom, readOnly = inRoom, error = codeError,
                keyboardType = KeyboardType.NumberPad, placeholder = "6 digits", maxLength = VoiceRooms.CODE_LENGTH,
            )
            VcTextField(token, { token = it.trim() }, "Temporary token (only if Agora asks)", leadingIcon = Icons.Outlined.Key, readOnly = inRoom, placeholder = "Leave empty in testing mode")
            status?.let {
                VcCard {
                    Text(it, style = MaterialTheme.typography.titleSmall, color = if (connected) VcColors.Primary else VcColors.TextPrimary)
                }
            }
            if (!inRoom) {
                PrimaryButton("Join room", onClick = ::joinChecked, icon = Icons.Outlined.Phone)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(if (muted) "Unmute" else "Mute", { muted = !muted; engine?.mute(muted) }, Modifier.weight(1f), icon = if (muted) Icons.Outlined.MicOff else Icons.Outlined.Mic)
                    OutlineButton(if (speaker) "Earpiece" else "Speaker", { speaker = !speaker; engine?.speaker(speaker) }, Modifier.weight(1f), icon = Icons.AutoMirrored.Outlined.VolumeUp)
                }
                PrimaryButton("Leave", onClick = { leave("Left the room.") }, icon = Icons.Outlined.CallEnd)
            }
        }
    }
}
