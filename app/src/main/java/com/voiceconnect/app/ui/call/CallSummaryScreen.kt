package com.voiceconnect.app.ui.call

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.TextLinkButton
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.onboarding.HeroIcon
import com.voiceconnect.app.ui.safety.ReportSheet
import com.voiceconnect.app.ui.theme.VcColors
import kotlinx.coroutines.launch

/** C3 Call summary: what was charged, a star rating, a call-problem report (refundable), and a last chance to report the person. */
@Composable
fun CallSummaryScreen(
    callId: String,
    peerId: String,
    peerName: String,
    seconds: Int,
    chips: Int,
    balance: Int,
    snackbar: SnackbarHostState,
    onDone: () -> Unit,
    onBuyChips: () -> Unit,
) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    var reporting by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf(false) }
    var rating by remember { mutableStateOf(0) }
    val me by container.profile.me.collectAsStateWithLifecycle()
    val isCaller = me?.role == com.voiceconnect.core.model.UserRole.CALLER
    Column(
        Modifier.fillMaxSize().background(VcColors.softBrush).statusBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        HeroIcon(Icons.Filled.CallEnd, 112.dp)
        Text("Call with $peerName ended", style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
        VcCard(Modifier.widthIn(max = 480.dp)) {
            Line("Duration", "%d min %02d s".format(seconds / 60, seconds % 60))
            if (isCaller) {
                Line("Chips charged", chips.toString())
                Line("Balance left", "$balance chips")
            }
        }
        if (isCaller && seconds > 0) {
            Text(if (rating == 0) "How was your call?" else "Thanks for rating", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
            StarRating(rating, { n ->
                rating = n
                scope.launch { runCatching { container.calls.feedback(callId, n, null, "") } }
            })
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.widthIn(max = 480.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Done", onDone)
            if (isCaller && balance < 5) OutlineButton("Buy chips", onBuyChips)
            if (isCaller) TextLinkButton("Problem with this call?", { problem = true })
            TextLinkButton("Report $peerName", { reporting = true }, color = VcColors.Danger)
        }
    }
    if (problem) {
        CallProblemSheet(onDismiss = { problem = false }) { p, note ->
            problem = false
            scope.launch {
                val msg = try {
                    container.calls.feedback(callId, null, p, note)
                    "Thanks. We'll check this call and reply within 2 days."
                } catch (e: AppException) { e.userMessage }
                snackbar.showSnackbar(msg)
            }
        }
    }
    if (reporting) {
        ReportSheet(peerName, onDismiss = { reporting = false }) { reason, note, block ->
            reporting = false
            scope.launch {
                val msg = try {
                    container.safety.report(peerId, reason, note, null, block)
                    "Report sent. Our team will review it."
                } catch (e: AppException) { e.userMessage }
                snackbar.showSnackbar(msg)
            }
        }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
    }
}
