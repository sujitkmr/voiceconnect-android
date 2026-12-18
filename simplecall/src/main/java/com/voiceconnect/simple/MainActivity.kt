package com.voiceconnect.simple

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voiceconnect.core.call.Availability
import com.voiceconnect.core.call.CallPhase
import com.voiceconnect.core.call.Person
import com.voiceconnect.core.profile.Onboarding

private val Purple = Color(0xFF4A1D96)
private val PurpleDark = Color(0xFF1E0B47)
private val Bg = Color(0xFFF6F3FB)
private val Green = Color(0xFF16A34A)
private val Amber = Color(0xFFF59E0B)
private val Red = Color(0xFFDC2626)
private val Grey = Color(0xFF9CA3AF)
private val Ink = Color(0xFF1F1A2E)
private val Muted = Color(0xFF6B6478)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Purple, background = Bg)) { VoiceConnectScreen() }
        }
    }

    /** While a call is ringing or on, keep the screen awake and show over the lock screen. */
    fun keepAwake(on: Boolean) {
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(on); setTurnScreenOn(on) }
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}

private fun statusColor(a: Availability) = when (a) {
    Availability.AVAILABLE -> Green
    Availability.BUSY -> Amber
    Availability.AWAY -> Amber
    Availability.OFFLINE -> Grey
}

@Composable
fun VoiceConnectScreen(vm: CallViewModel = viewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    // First open (and any unfinished setup): onboarding. A finished profile goes straight to calling.
    if (!Onboarding.done(s.profile, vm.otp)) {
        OnboardingFlow(s.profile, vm.otp, vm)
        return
    }
    CallingScreen(s, vm)
}

@Composable
private fun CallingScreen(s: UiState, vm: CallViewModel) {
    val ctx = LocalContext.current
    var micGranted by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) }
    var pendingCall by remember { mutableStateOf<Person?>(null) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        micGranted = r[Manifest.permission.RECORD_AUDIO] == true
        pendingCall?.let { if (micGranted) vm.call(it) }
        pendingCall = null
    }
    val perms = remember {
        if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.RECORD_AUDIO)
    }
    LaunchedEffect(Unit) { if (!micGranted) askMic.launch(perms) }

    val inCallUi = s.call.phase != CallPhase.IDLE
    val activity = ctx as? MainActivity
    DisposableEffect(s.call.active) {
        activity?.keepAwake(s.call.active)
        onDispose { }
    }

    Box(Modifier.fillMaxSize().background(Bg)) {
        Lobby(
            s = s,
            micGranted = micGranted,
            onAskMic = { askMic.launch(perms) },
            onCall = { p -> if (micGranted) vm.call(p) else { pendingCall = p; askMic.launch(perms) } },
            vm = vm,
        )
        AnimatedVisibility(inCallUi, enter = fadeIn(), exit = fadeOut()) {
            BackHandler { /* stay on the call screen; use the buttons */ }
            CallOverlay(s, vm, micGranted, onAcceptNeedsMic = { askMic.launch(perms) })
        }
    }
}

// ---------------------------------------------------------------- Main screen

@Composable
private fun Lobby(s: UiState, micGranted: Boolean, onAskMic: () -> Unit, onCall: (Person) -> Unit, vm: CallViewModel) {
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val wide = maxWidth >= 640.dp
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = if (wide) 960.dp else 560.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Header(s.connection)
                if (s.connection == Connection.FAILED) ConnectError(s, vm)
                if (!micGranted) MicBanner(onAskMic)
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                        Box(Modifier.weight(1f)) { YouCard(s, vm) }
                        Box(Modifier.weight(1.4f)) { People(s, onCall) }
                    }
                } else {
                    YouCard(s, vm)
                    People(s, onCall)
                }
            }
        }
    }
}

@Composable
private fun Header(c: Connection) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("VoiceConnect", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Purple, modifier = Modifier.weight(1f))
        val (label, color) = when (c) {
            Connection.ONLINE -> "You're online" to Green
            Connection.CONNECTING -> "Connecting…" to Amber
            Connection.RECONNECTING -> "Reconnecting…" to Amber
            Connection.FAILED -> "Offline" to Red
        }
        Row(
            Modifier.clip(RoundedCornerShape(50)).background(color.copy(alpha = 0.12f)).padding(horizontal = 12.dp, vertical = 6.dp).testTag("connection"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Dot(color, 8.dp)
            Spacer(Modifier.size(6.dp))
            Text(label, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ConnectError(s: UiState, vm: CallViewModel) {
    var appId by rememberSaveable { mutableStateOf(s.appId) }
    Card(Color(0xFFFFF1F1)) {
        Text(s.error.orEmpty(), color = Red, fontSize = 14.sp, modifier = Modifier.testTag("error"))
        OutlinedTextField(appId, { appId = it.trim() }, label = { Text("Agora App ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = { vm.retry(appId) }, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
    }
}

@Composable
private fun MicBanner(onAsk: () -> Unit) {
    Card(Color(0xFFFFF7E6)) {
        Text("Allow the microphone so the other person can hear you.", color = Ink, fontSize = 14.sp)
        TextButton(onClick = onAsk) { Text("Allow microphone", fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
private fun YouCard(s: UiState, vm: CallViewModel) {
    var editing by remember { mutableStateOf(false) }
    var pickingAvatar by remember { mutableStateOf(false) }
    Card(Color.White) {
        Text("YOU", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            val myStatus = when {
                s.connection != Connection.ONLINE -> Availability.OFFLINE
                s.call.active -> Availability.BUSY
                !s.takingCalls -> Availability.AWAY
                else -> Availability.AVAILABLE
            }
            Box(Modifier.clickable { pickingAvatar = true }.testTag("my_avatar")) { Avatar(s.myName, 52.dp, statusColor(myStatus), avatar = s.profile.avatar) }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    s.myName, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable { editing = true }.testTag("my_name"),
                )
                Text(
                    s.profile.languages.joinToString(" · ").ifBlank { "Tap your name to change it" },
                    fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "Change avatar", fontSize = 13.sp, color = Purple, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { pickingAvatar = true }.testTag("change_avatar").padding(top = 2.dp),
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Bg).padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Available for calls", fontWeight = FontWeight.SemiBold, color = Ink)
                Text(if (s.takingCalls) "Others can call you" else "You won't get calls", fontSize = 12.sp, color = Muted)
            }
            Switch(
                checked = s.takingCalls, onCheckedChange = vm::setTakingCalls,
                colors = SwitchDefaults.colors(checkedTrackColor = Green),
                modifier = Modifier.testTag("available"),
            )
        }
    }
    if (pickingAvatar) {
        AlertDialog(
            onDismissRequest = { pickingAvatar = false },
            title = { Text("Change avatar") },
            text = { AvatarGrid(s.profile.gender, s.profile.avatar) { vm.setAvatar(it); pickingAvatar = false } },
            confirmButton = { TextButton(onClick = { pickingAvatar = false }) { Text("Close") } },
        )
    }
    if (editing) {
        var name by rememberSaveable { mutableStateOf(s.myName) }
        AlertDialog(
            onDismissRequest = { editing = false },
            title = { Text("Your name") },
            text = {
                OutlinedTextField(
                    name, { name = it.take(20) }, singleLine = true, isError = Onboarding.validName(name) == null,
                    supportingText = { Text("2-20 letters or numbers") }, modifier = Modifier.testTag("name_field"),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { vm.setMyName(name); editing = false }, enabled = Onboarding.validName(name) != null,
                    modifier = Modifier.testTag("name_save"),
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun People(s: UiState, onCall: (Person) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val here = s.people.count { it.online }
        Text(
            if (here == 0) "OTHER PERSON" else "ONLINE NOW · $here",
            fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Muted, letterSpacing = 1.sp,
        )
        if (s.people.isEmpty()) {
            Card(Color.White) {
                Text("No one else is here yet", fontWeight = FontWeight.SemiBold, color = Ink, fontSize = 16.sp)
                Text(
                    "Open VoiceConnect on the other phone. It shows up here by itself, and you can call each other.",
                    color = Muted, fontSize = 14.sp, modifier = Modifier.testTag("empty"),
                )
            }
        }
        s.people.forEach { p -> PersonCard(p, enabled = s.connection == Connection.ONLINE && !s.call.active, onCall = { onCall(p) }) }
    }
}

@Composable
private fun PersonCard(p: Person, enabled: Boolean, onCall: () -> Unit) {
    val a = p.availability
    Card(Color.White) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.name, 52.dp, statusColor(a), avatar = p.avatar)
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("peer_name"))
                if (p.languages.isNotEmpty()) Text(p.languages.joinToString(" · "), fontSize = 12.sp, color = Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(statusColor(a), 8.dp)
                    Spacer(Modifier.size(6.dp))
                    Text(
                        if (a == Availability.AVAILABLE) "Available to call" else a.label,
                        color = statusColor(a).let { if (it == Grey) Muted else it }, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("peer_status").semantics { contentDescription = a.name },
                    )
                }
            }
            val can = enabled && p.canCall
            Button(
                onClick = onCall, enabled = can, shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Green, disabledContainerColor = Color(0xFFE5E7EB)),
                modifier = Modifier.height(48.dp).testTag("call"),
            ) { Text("📞  Call", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = if (can) Color.White else Muted) }
        }
    }
}

// ---------------------------------------------------------------- Call screen

@Composable
private fun CallOverlay(s: UiState, vm: CallViewModel, micGranted: Boolean, onAcceptNeedsMic: () -> Unit) {
    val c = s.call
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Purple, PurpleDark))).clickable(enabled = false) {}.safeDrawingPadding(),
    ) {
        Column(
            Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(top = 48.dp)) {
                Text(
                    when (c.phase) {
                        CallPhase.CALLING -> "Calling"
                        CallPhase.RINGING -> "Incoming call"
                        CallPhase.CONNECTED -> "On a call"
                        else -> "Call ended"
                    }.uppercase(),
                    color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(28.dp))
                val peerAvatar = s.people.firstOrNull { it.id == c.peerId }?.avatar
                Avatar(c.peerName, 120.dp, null, dark = true, avatar = peerAvatar, animated = c.phase == CallPhase.CALLING || c.phase == CallPhase.RINGING)
                Spacer(Modifier.height(20.dp))
                Text(c.peerName, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(10.dp))
                val line = when (c.phase) {
                    CallPhase.CALLING -> "Ringing…"
                    CallPhase.RINGING -> "wants to talk to you"
                    CallPhase.CONNECTED -> if (s.voiceConnected) "Connected  %d:%02d".format(s.seconds / 60, s.seconds % 60) else "Connecting…"
                    else -> c.endText
                }
                Text(
                    line, color = if (c.phase == CallPhase.CONNECTED && s.voiceConnected) Color(0xFF86EFAC) else Color.White.copy(alpha = 0.85f),
                    fontSize = 18.sp, textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(if (c.phase == CallPhase.ENDED) "ended" else "callStatus"),
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 32.dp)) {
                when (c.phase) {
                    CallPhase.CALLING -> RoundAction("Cancel", "✕", Red, "cancel", vm::hangUp)
                    CallPhase.RINGING -> Row(horizontalArrangement = Arrangement.spacedBy(64.dp)) {
                        RoundAction("Decline", "✕", Red, "decline", vm::decline)
                        RoundAction("Accept", "📞", Green, "accept") { if (micGranted) vm.accept() else { vm.accept(); onAcceptNeedsMic() } }
                    }
                    CallPhase.CONNECTED -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(40.dp)) {
                            ToggleAction(if (s.muted) "Unmute" else "Mute", "🎙", s.muted, "mute", vm::toggleMute)
                            ToggleAction("Speaker", "🔊", s.speaker, "speaker", vm::toggleSpeaker)
                        }
                        Spacer(Modifier.height(32.dp))
                        RoundAction("Hang up", "✕", Red, "hang_up", vm::hangUp)
                    }
                    else -> Spacer(Modifier.height(96.dp))
                }
            }
        }
    }
}

@Composable
private fun RoundAction(label: String, glyph: String, color: Color, tag: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick, shape = CircleShape, color = color,
            modifier = Modifier.size(76.dp).testTag(tag).semantics { contentDescription = label },
        ) {
            Box(contentAlignment = Alignment.Center) { Text(glyph, fontSize = 28.sp, color = Color.White) }
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, fontSize = 14.sp)
    }
}

@Composable
private fun ToggleAction(label: String, glyph: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            onClick = onClick, shape = CircleShape, color = if (on) Color.White else Color.White.copy(alpha = 0.15f),
            modifier = Modifier.size(60.dp).testTag(tag).semantics { contentDescription = label },
        ) {
            Box(contentAlignment = Alignment.Center) { Text(glyph, fontSize = 22.sp) }
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, fontSize = 13.sp)
    }
}

// ---------------------------------------------------------------- Bits

@Composable
private fun Card(color: Color, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(color).border(1.dp, Color(0xFFECE6F5), RoundedCornerShape(20.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}

@Composable
private fun Dot(color: Color, size: Dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
private fun Avatar(name: String, size: Dp, status: Color?, dark: Boolean = false, avatar: String? = null, animated: Boolean = false) {
    Box(Modifier.size(size)) {
        if (AvatarArt.res(avatar) != null) AvatarPicture(avatar!!, size, animated = animated) else Box(
            Modifier.size(size).clip(CircleShape).background(if (dark) Color.White.copy(alpha = 0.15f) else Color(0xFFEDE7F8)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                name.trim().firstOrNull()?.uppercase() ?: "?",
                fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else Purple,
            )
        }
        if (status != null) {
            Box(
                Modifier.align(Alignment.BottomEnd).size(size * 0.3f).clip(CircleShape).background(Color.White).padding(size * 0.05f),
            ) { Box(Modifier.fillMaxSize().clip(CircleShape).background(status)) }
        }
    }
}
