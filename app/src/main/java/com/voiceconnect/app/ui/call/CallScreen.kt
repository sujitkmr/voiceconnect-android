package com.voiceconnect.app.ui.call

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.voiceconnect.app.call.CallService
import com.voiceconnect.app.data.CallReceipt
import com.voiceconnect.app.ui.components.Avatar
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.VerifiedTick
import com.voiceconnect.app.ui.safety.ReportSheet
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.app.ui.vcViewModel
import com.voiceconnect.core.model.Language

/** C2 Call screen: Calling, Ringing, In call and On hold states from the reference, plus cost and safety. */
@Composable
fun CallScreen(peerId: String, incomingCallId: String?, onFinished: (CallReceipt?, String) -> Unit, onClose: () -> Unit) {
    val vm = vcViewModel(key = "call-$peerId-${incomingCallId.orEmpty()}") {
        CallViewModel(peerId, incomingCallId, it.calls, it.discovery, it.safety, it.callEngine)
    }
    val s by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var micDenied by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }

    val permissions = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) vm.start() else micDenied = true
    }
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (granted) vm.start() else launcher.launch(permissions)
    }
    LaunchedEffect(s.phase) {
        when (s.phase) {
            CallPhase.CONNECTED -> CallService.start(context, s.peer?.displayName ?: "")
            CallPhase.ENDED, CallPhase.FAILED -> CallService.stop(context)
            else -> Unit
        }
        if (s.phase == CallPhase.ENDED) {
            // A call nobody answered has nothing to summarise; go straight back.
            val r = s.receipt?.takeIf { it.connectedSeconds > 0 }
            if (r == null && s.message != null) snackbar.showSnackbar(s.message!!)
            onFinished(r, s.peer?.displayName ?: "")
        }
    }
    LaunchedEffect(s.message) { s.message?.let { snackbar.showSnackbar(it); vm.messageShown() } }
    // v1.5.0: the caller hears a ringing tone while the call is placed, and a short beep when it connects.
    val placing = !s.incoming && (s.phase == CallPhase.CALLING || s.phase == CallPhase.RINGING)
    androidx.compose.runtime.DisposableEffect(placing) {
        val tone = if (placing) RingbackTone.start() else null
        onDispose { tone?.release() }
    }
    LaunchedEffect(s.phase) { if (s.phase == CallPhase.CONNECTED && !s.incoming) RingbackTone.beep() }
    BackHandler(enabled = s.phase in setOf(CallPhase.CALLING, CallPhase.RINGING, CallPhase.CONNECTED, CallPhase.ON_HOLD)) {
        // Back keeps the call running in the background with its notification; it doesn't hang up by accident.
        (context as? android.app.Activity)?.moveTaskToBack(true)
    }

    Box(Modifier.fillMaxSize().background(VcColors.callBrush)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(16.dp))
            PhaseChip(s)
            Spacer(Modifier.height(36.dp))

            when {
                micDenied -> MicDenied(onClose)
                s.phase == CallPhase.FAILED -> CallFailed(s.error ?: "The call couldn't start.", onClose)
                else -> {
                    PulsingAvatar(s)
                    Spacer(Modifier.height(20.dp))
                    PeerInfo(s)
                    Spacer(Modifier.height(20.dp))
                    StatusLine(s)
                    if (s.noAudio) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "Test mode: voice isn't switched on for this server yet, so this call has no sound.",
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Controls(s, vm::toggleMute, vm::toggleSpeaker, vm::toggleHold, onReport = { reporting = true }, onBlock = vm::block)
                    Spacer(Modifier.height(28.dp))
                    EndButton(enabled = s.phase != CallPhase.ENDING, onClick = vm::hangUp)
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 120.dp))
    }

    if (reporting) {
        ReportSheet(s.peer?.displayName ?: "this person", onDismiss = { reporting = false }) { reason, note, block ->
            vm.report(reason, note, block)
            reporting = false
        }
    }
}

@Composable
private fun PhaseChip(s: CallUiState) {
    val (text, dot) = when (s.phase) {
        CallPhase.PREPARING, CallPhase.CALLING -> "Calling…" to VcColors.Online
        CallPhase.RINGING -> "Ringing…" to VcColors.Online
        CallPhase.CONNECTED -> "In call" to VcColors.Online
        CallPhase.ON_HOLD -> "Call on hold" to VcColors.Warning
        CallPhase.ENDING, CallPhase.ENDED -> "Call ended" to VcColors.Danger
        CallPhase.FAILED -> "Call failed" to VcColors.Danger
    }
    Row(
        Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (s.phase == CallPhase.ON_HOLD) Icon(Icons.Filled.Pause, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        else Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, style = MaterialTheme.typography.titleSmall)
    }
}

/** The single looping animation in the app: a soft ring while the call is being placed. */
@Composable
private fun PulsingAvatar(s: CallUiState) {
    val placing = s.phase == CallPhase.CALLING || s.phase == CallPhase.RINGING
    val scale = if (placing) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(1f, 1.12f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "pulse").value
    } else 1f
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(220.dp)
                .scale(scale)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        val peer = s.peer
        Box(Modifier.size(180.dp).clip(CircleShape).border(4.dp, Color.White.copy(alpha = 0.7f), CircleShape)) {
            if (peer != null) Avatar(peer.avatarUrl, peer.displayName, peer.id, 180.dp)
        }
        if (s.phase == CallPhase.ON_HOLD) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(52.dp).clip(CircleShape).background(VcColors.CallBottom).border(2.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Pause, contentDescription = "On hold", tint = Color.White) }
        }
    }
}

@Composable
private fun PeerInfo(s: CallUiState) {
    val p = s.peer ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(p.displayName, style = MaterialTheme.typography.headlineSmall, color = Color.White)
        if (p.isVerified) { Spacer(Modifier.width(8.dp)); VerifiedTick() }
    }
    Spacer(Modifier.height(6.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("${p.city}, ${p.state}", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
    }
    p.languages.firstOrNull()?.let { code ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Language, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(Language.fromCode(code)?.displayName ?: code, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

private fun clock(seconds: Int) = "%02d:%02d:%02d".format(seconds / 3600, (seconds / 60) % 60, seconds % 60)

@Composable
private fun StatusLine(s: CallUiState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(clock(s.connectedSeconds), style = MaterialTheme.typography.headlineSmall, color = Color.White)
        if (s.ratePerMinute > 0 && s.phase in setOf(CallPhase.CONNECTED, CallPhase.ON_HOLD)) {
            Text(
                "₹${s.chipsSoFar} so far · ₹${s.ratePerMinute}/min",
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (s.phase == CallPhase.ON_HOLD) {
            Spacer(Modifier.height(8.dp))
            Text("On hold for ${clock(s.holdSeconds)}. Hold time is charged.", color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall)
        }
        if (s.lowBalanceWarning) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Only ${s.minutesLeft ?: 1} min of talk time left. The call ends automatically when your balance runs out.",
                color = Color.White,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(VcColors.Warning.copy(alpha = 0.35f)).padding(10.dp),
            )
        }
    }
}

@Composable
private fun Controls(
    s: CallUiState,
    onMute: () -> Unit,
    onSpeaker: () -> Unit,
    onHold: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
) {
    var more by remember { mutableStateOf(false) }
    val live = s.phase == CallPhase.CONNECTED || s.phase == CallPhase.ON_HOLD
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        CallControl(if (s.muted) Icons.Filled.MicOff else Icons.Filled.Mic, if (s.muted) "Unmute" else "Mute", s.muted, true, onMute)
        CallControl(Icons.AutoMirrored.Filled.VolumeUp, "Speaker", s.speaker, true, onSpeaker)
        CallControl(
            if (s.phase == CallPhase.ON_HOLD) Icons.Filled.PlayArrow else Icons.Filled.Pause,
            if (s.phase == CallPhase.ON_HOLD) "Resume" else "Hold",
            s.phase == CallPhase.ON_HOLD, live, onHold,
        )
        Box {
            CallControl(Icons.Filled.MoreHoriz, "More", false, true) { more = true }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }) {
                DropdownMenuItem(text = { Text("Report") }, onClick = { more = false; onReport() })
                DropdownMenuItem(text = { Text("Block and end call") }, onClick = { more = false; onBlock() })
            }
        }
    }
}

@Composable
private fun CallControl(icon: ImageVector, label: String, active: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(if (active) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.1f))
                .border(if (active) 2.dp else 1.dp, if (active) Color(0xFF7DD3FC) else Color.White.copy(alpha = 0.2f), CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(28.dp)) }
        Spacer(Modifier.height(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun EndButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(76.dp)
            .clip(CircleShape)
            .background(VcColors.Danger)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "End call" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Filled.CallEnd, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp)) }
}

@Composable
private fun MicDenied(onClose: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(Icons.Filled.MicOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(64.dp))
        Text("Microphone access is needed for calls", style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center)
        Text(
            "VoiceConnect uses the microphone only while you are on a call, and never records it. You can allow it in Settings > Apps > VoiceConnect > Permissions.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
        OutlineButton("Close", onClose)
    }
}

@Composable
private fun CallFailed(message: String, onClose: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(message, style = MaterialTheme.typography.titleMedium, color = Color.White, textAlign = TextAlign.Center)
        PrimaryButton("Close", onClose)
    }
}


/** Ringback tone through the call audio stream (the "tring tring" heard while the other phone rings). */
private object RingbackTone {
    fun start(): android.media.ToneGenerator? = runCatching {
        android.media.ToneGenerator(android.media.AudioManager.STREAM_VOICE_CALL, 80).also { it.startTone(android.media.ToneGenerator.TONE_SUP_RINGTONE) }
    }.getOrNull()

    suspend fun beep() {
        val g = runCatching { android.media.ToneGenerator(android.media.AudioManager.STREAM_VOICE_CALL, 70) }.getOrNull() ?: return
        runCatching { g.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 180) }
        kotlinx.coroutines.delay(300)
        g.release()
    }
}
