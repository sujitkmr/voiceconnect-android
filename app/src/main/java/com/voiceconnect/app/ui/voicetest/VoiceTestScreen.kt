package com.voiceconnect.app.ui.voicetest

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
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
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig

/**
 * Test-only: two phones type the same room name and talk over Agora with no server.
 * Uses the Agora App ID built into test APKs (AGORA_TEST_APP_ID). Works when the Agora project
 * has no certificate, or with a temporary token made in the Agora console for that room name.
 */
private class VoiceTestEngine(context: Context, appId: String, private val onStatus: (String, Int) -> Unit) {
    private var others = mutableSetOf<Int>()
    private val handler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) = onStatus("In room \"$channel\". Waiting for the other phone…", others.size)
        override fun onUserJoined(uid: Int, elapsed: Int) { others.add(uid); onStatus("Connected. Talk now.", others.size) }
        override fun onUserOffline(uid: Int, reason: Int) {
            others.remove(uid)
            onStatus(if (others.isEmpty()) "The other phone left. Waiting…" else "Connected. Talk now.", others.size)
        }
        override fun onConnectionStateChanged(state: Int, reason: Int) {
            if (state == Constants.CONNECTION_STATE_FAILED) onStatus(reasonText(reason), others.size)
        }
        override fun onError(err: Int) {
            Log.w("VoiceTest", "Agora error $err")
            if (err == 109 || err == 110) { // token expired / invalid token
                onStatus("Agora needs a token. Paste a temporary token for this room, or use a project without a certificate.", others.size)
            } else if (err == 101) { // invalid App ID
                onStatus("Agora didn't accept the App ID.", others.size)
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

    fun join(room: String, token: String?): Boolean {
        val options = ChannelMediaOptions().apply {
            channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
            clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
            publishMicrophoneTrack = true
            autoSubscribeAudio = true
        }
        return engine.joinChannel(token?.takeIf { it.isNotBlank() }, room, 0, options) >= 0
    }

    fun mute(on: Boolean) { engine.muteLocalAudioStream(on) }
    fun speaker(on: Boolean) { engine.setEnableSpeakerphone(on) }

    fun leave() {
        engine.leaveChannel()
        RtcEngine.destroy()
    }

    private fun reasonText(reason: Int) = when (reason) {
        8, 9 -> // invalid token, token expired
            "Agora needs a token. Paste a temporary token for this room, or use a project without a certificate."
        6 -> "Agora didn't accept the App ID."
        else -> "Couldn't connect (reason $reason). Check the internet and try again."
    }
}

@Composable
fun VoiceTestScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var room by remember { mutableStateOf("vc-test") }
    var token by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var peers by remember { mutableStateOf(0) }
    var engine by remember { mutableStateOf<VoiceTestEngine?>(null) }
    var muted by remember { mutableStateOf(false) }
    var speaker by remember { mutableStateOf(true) }

    fun start() {
        val e = runCatching {
            VoiceTestEngine(context, BuildConfig.AGORA_TEST_APP_ID) { s, n ->
                ContextCompat.getMainExecutor(context).execute { status = s; peers = n }
            }
        }.getOrElse { status = "Couldn't start voice: ${it.message}"; return }
        e.speaker(speaker)
        if (e.join(room.trim(), token.trim())) { engine = e; status = "Joining…" } else { e.leave(); status = "Couldn't join the room." }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) start() else status = "Allow the microphone to test calls."
    }

    DisposableEffect(Unit) { onDispose { engine?.leave() } }

    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Voice test", onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            InfoStrip(Icons.Outlined.Info, "For testing only. Open this on two phones, type the same room name on both and tap Join. You'll hear each other over the internet. No chips are used.")
            val inRoom = engine != null
            VcTextField(room, { room = it.filter { c -> c.isLetterOrDigit() || c == '-' || c == '_' }.take(40) }, "Room name", leadingIcon = Icons.Outlined.MeetingRoom, readOnly = inRoom)
            VcTextField(token, { token = it.trim() }, "Temporary token (only if Agora asks)", leadingIcon = Icons.Outlined.Key, readOnly = inRoom, placeholder = "Leave empty if your project has no certificate")
            status?.let {
                VcCard {
                    Text(it, style = MaterialTheme.typography.titleSmall, color = if (peers > 0) VcColors.Primary else VcColors.TextPrimary, modifier = Modifier.padding(16.dp))
                }
            }
            if (!inRoom) {
                PrimaryButton("Join room", onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) start()
                    else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }, enabled = room.isNotBlank(), icon = Icons.Outlined.Phone)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlineButton(if (muted) "Unmute" else "Mute", { muted = !muted; engine?.mute(muted) }, Modifier.weight(1f), icon = if (muted) Icons.Outlined.MicOff else Icons.Outlined.Mic)
                    OutlineButton(if (speaker) "Earpiece" else "Speaker", { speaker = !speaker; engine?.speaker(speaker) }, Modifier.weight(1f), icon = Icons.AutoMirrored.Outlined.VolumeUp)
                }
                PrimaryButton("Leave", onClick = { engine?.leave(); engine = null; peers = 0; muted = false; status = "Left the room." }, icon = Icons.Outlined.CallEnd)
            }
        }
    }
}
