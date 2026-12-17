package com.voiceconnect.app.ui.call

import android.media.RingtoneManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.data.IncomingCall
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.Avatar
import com.voiceconnect.app.ui.theme.VcColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Someone is calling: ringtone, caller's first name and city, Accept or Decline. Receiving a call is free. */
@Composable
fun IncomingCallScreen(call: IncomingCall, onAccept: () -> Unit, onGone: () -> Unit) {
    val container = appContainer()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val ringtone = runCatching {
            RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))
        }.getOrNull()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) ringtone?.isLooping = true
        runCatching { ringtone?.play() }
        // The screen rings now, so the notification doesn't need to.
        com.voiceconnect.app.push.CallNotifications.cancel(context, call.callId)
        onDispose { runCatching { ringtone?.stop() } }
    }
    // Stop ringing when the caller gives up or the call times out.
    LaunchedEffect(call.callId) {
        while (true) {
            delay(3_000)
            val still = runCatching { container.calls.incoming().any { it.callId == call.callId } }.getOrDefault(true)
            if (!still) com.voiceconnect.app.push.CallNotifications.cancel(context, call.callId)
            if (!still && !busy) { onGone(); break }
        }
    }
    BackHandler { }

    Box(Modifier.fillMaxSize().background(VcColors.callBrush)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(48.dp))
            Text("Incoming voice call", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(32.dp))
            Avatar(call.callerAvatarUrl, call.callerName, call.callerId, 128.dp)
            Spacer(Modifier.height(20.dp))
            Text(call.callerName, color = Color.White, style = MaterialTheme.typography.headlineSmall)
            if (call.callerCity.isNotBlank()) Text(call.callerCity, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodyMedium)
            val info = call.callerInfo
            val facts = listOfNotNull(
                if (info.isVerified) "Verified" else "Not verified",
                if (info.isNewUser) "New member" else null,
                when (info.callsWithYou) { 0 -> "First call with you"; 1 -> "1 call with you before"; else -> "${info.callsWithYou} calls with you before" },
            )
            Spacer(Modifier.height(6.dp))
            Text(facts.joinToString(" · "), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(12.dp))
            Text(
                "Receiving calls is free. You can report or block during the call.",
                color = Color.White.copy(alpha = 0.7f),
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                RoundAction("Decline", Icons.Filled.CallEnd, VcColors.Danger) {
                    if (busy) return@RoundAction
                    busy = true
                    scope.launch { runCatching { container.calls.decline(call.callId) }; onGone() }
                }
                RoundAction("Accept", Icons.Filled.Call, VcColors.Online) {
                    if (busy) return@RoundAction
                    busy = true
                    onAccept()
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun RoundAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(76.dp).clip(CircleShape).background(color)) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}
