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

/** C3 Call summary: what was charged, and a last chance to report. */
@Composable
fun CallSummaryScreen(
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
            Line("Chips charged", chips.toString())
            Line("Balance left", "$balance chips")
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.widthIn(max = 480.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton("Done", onDone)
            if (balance < 5) OutlineButton("Buy chips", onBuyChips)
            TextLinkButton("Report this call", { reporting = true }, color = VcColors.Danger)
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
