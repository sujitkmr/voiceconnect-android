package com.voiceconnect.calltest

import android.Manifest
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

private val Purple = Color(0xFF4A1D96)
private val Green = Color(0xFF16A34A)
private val Red = Color(0xFFDC2626)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Keep the screen on so the listener's phone stays reachable during the test.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Purple)) { CallTestApp() }
        }
    }
}

@Composable
fun CallTestApp(vm: CallTestViewModel = viewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { mic.launch(Manifest.permission.RECORD_AUDIO) }

    Column(
        Modifier.fillMaxSize().background(Color(0xFFF8F5FB)).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("VC Call Test", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Purple)
        Text("My ID: ${s.myId.take(8)}…", color = Color.Gray, fontSize = 12.sp)
        s.error?.let { Text(it, color = Red, modifier = Modifier.testTag("error")) }
        when (s.phase) {
            Phase.SETUP, Phase.CONNECTING -> Setup(s, vm)
            Phase.ONLINE -> Online(s, vm)
            Phase.CALLING -> CallBox(s) {
                Text("Calling ${s.peerName}…", fontSize = 22.sp)
                RedButton("Cancel", vm::hangUp)
            }
            Phase.INCOMING -> CallBox(s) {
                Text("${s.peerName} is calling", fontSize = 22.sp, modifier = Modifier.testTag("incoming"))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = vm::accept, colors = ButtonDefaults.buttonColors(containerColor = Green), modifier = Modifier.testTag("accept")) { Text("Accept") }
                    RedButton("Decline", vm::decline)
                }
            }
            Phase.IN_CALL -> CallBox(s) {
                Text("In call with ${s.peerName}", fontSize = 22.sp)
                Text(
                    if (s.voiceConnected) "Voice connected  %d:%02d".format(s.seconds / 60, s.seconds % 60) else s.status,
                    color = if (s.voiceConnected) Green else Color.Gray,
                    modifier = Modifier.testTag("voiceStatus"),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::toggleMute) { Text(if (s.muted) "Unmute" else "Mute") }
                    OutlinedButton(onClick = vm::toggleSpeaker) { Text(if (s.speaker) "Earpiece" else "Speaker") }
                }
                RedButton("Hang up", vm::hangUp)
            }
        }
        Text("Log", fontWeight = FontWeight.SemiBold)
        LazyColumn(Modifier.fillMaxWidth().weight(1f)) {
            items(s.log) { Text(it, fontSize = 11.sp, color = Color.DarkGray) }
        }
    }
}

@Composable
private fun Setup(s: UiState, vm: CallTestViewModel) {
    OutlinedTextField(s.name, vm::setName, label = { Text("Your name") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("name"))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Role.entries.forEach { r ->
            FilterChip(selected = s.role == r, onClick = { vm.setRole(r) }, label = { Text(r.label) }, modifier = Modifier.testTag("role_${r.name}"))
        }
    }
    OutlinedTextField(s.appId, vm::setAppId, label = { Text("Agora App ID (same on both phones)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Button(onClick = vm::goOnline, enabled = s.phase == Phase.SETUP, modifier = Modifier.fillMaxWidth().testTag("goOnline")) {
        Text(if (s.phase == Phase.CONNECTING) "Connecting…" else "Go online")
    }
}

@Composable
private fun Online(s: UiState, vm: CallTestViewModel) {
    Text(s.status, color = Green, modifier = Modifier.testTag("status"))
    val others = s.peers
    if (s.role == Role.SPEAKER) {
        val listeners = others.filter { it.role == Role.LISTENER }
        Text("Listeners online (${listeners.size})", fontWeight = FontWeight.SemiBold)
        if (listeners.isEmpty()) Text("No listener online yet. Open the app on the other phone as Listener and tap Go online.", color = Color.Gray)
        listeners.forEach { p ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold)
                        Text(if (p.busy) "Busy" else "Online", color = if (p.busy) Color(0xFFF59E0B) else Green, fontSize = 13.sp)
                    }
                    Button(onClick = { vm.call(p) }, enabled = !p.busy, modifier = Modifier.testTag("call_${p.name}")) { Text("Call") }
                }
            }
        }
    } else {
        Text("Waiting for calls. Keep this app open.", color = Color.Gray)
        Text("Speakers online: ${others.count { it.role == Role.SPEAKER }}")
    }
    Spacer(Modifier.height(4.dp))
    OutlinedButton(onClick = vm::goOffline) { Text("Go offline") }
}

@Composable
private fun CallBox(s: UiState, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            content()
        }
    }
}

@Composable
private fun RedButton(text: String, onClick: () -> Unit) {
    Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = Red), modifier = Modifier.testTag(text.lowercase().replace(' ', '_'))) { Text(text) }
    Spacer(Modifier.width(0.dp))
}
