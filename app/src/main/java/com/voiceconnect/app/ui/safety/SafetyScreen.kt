package com.voiceconnect.app.ui.safety

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.LocalPhone
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.BuildConfig
import com.voiceconnect.app.data.AppException
import com.voiceconnect.app.data.ReportSummary
import com.voiceconnect.app.ui.appContainer
import com.voiceconnect.app.ui.components.Avatar
import com.voiceconnect.app.ui.components.EmptyState
import com.voiceconnect.app.ui.components.GradientTopBar
import com.voiceconnect.app.ui.components.SettingRow
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.onboarding.LegalDoc
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.model.Profile
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private val TIPS = listOf(
    "Keep your phone number, address, UPI ID and social handles private.",
    "Never send money or gift cards to anyone you meet here.",
    "If a call turns sexual, threatening or asks for money, end it and report it.",
    "Block someone at any time. They won't be told, and they can't find or call you.",
)

/** S1 Safety centre (the reference's "Confidence" tab). */
@Composable
fun SafetyScreen(onBlocked: () -> Unit, onReports: () -> Unit, onLegal: (LegalDoc) -> Unit) {
    val context = LocalContext.current
    LazyColumn(
        Modifier.fillMaxSize().background(VcColors.Background),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { GradientTopBar("Safety centre", onBack = null) }
        item {
            VcCard(Modifier.padding16()) {
                Text("Staying safe on VoiceConnect", style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary)
                Spacer(Modifier.height(8.dp))
                TIPS.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium, color = VcColors.TextPrimary, modifier = Modifier.padding(vertical = 4.dp)) }
            }
        }
        item { SettingRow(Icons.Outlined.Block, "Blocked people", subtitle = "See and unblock", onClick = onBlocked, modifier = Modifier.padding16()) }
        item { SettingRow(Icons.Outlined.Flag, "My reports", subtitle = "Status of reports you sent", onClick = onReports, modifier = Modifier.padding16()) }
        item { SettingRow(Icons.Outlined.Gavel, "Community guidelines", onClick = { onLegal(LegalDoc.GUIDELINES) }, modifier = Modifier.padding16()) }
        item {
            SettingRow(
                Icons.Outlined.MailOutline, "Contact the safety team", subtitle = BuildConfig.SUPPORT_EMAIL,
                onClick = {
                    val i = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:${BuildConfig.SUPPORT_EMAIL}"))
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "Safety report")
                    runCatching { context.startActivity(i) }
                },
                modifier = Modifier.padding16(),
            )
        }
        item {
            SettingRow(
                Icons.Outlined.LocalPhone, "In an emergency, call 112", subtitle = "India's emergency number",
                onClick = { runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:112"))) } },
                tint = VcColors.Danger,
                modifier = Modifier.padding16(),
            )
        }
    }
}

private fun Modifier.padding16(): Modifier = this.fillMaxWidth().padding(horizontal = 16.dp)

/** Blocked people, with unblock. */
@Composable
fun BlockedUsersScreen(snackbar: SnackbarHostState, onBack: () -> Unit) {
    val container = appContainer()
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Profile>?>(null) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(reload) {
        list = try { container.safety.blockedUsers() } catch (e: AppException) { snackbar.showSnackbar(e.userMessage); emptyList() }
    }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("Blocked people", onBack)
        val items = list
        if (items != null && items.isEmpty()) {
            EmptyState(Icons.Outlined.Shield, "No one is blocked", "When you block someone they can't see your profile or call you.")
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items.orEmpty(), key = { it.id }) { p ->
                VcCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(p.avatarUrl, p.displayName, p.id, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(p.displayName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            scope.launch {
                                try { container.safety.unblock(p.id); reload++ } catch (e: AppException) { snackbar.showSnackbar(e.userMessage) }
                            }
                        }) { Text("Unblock", color = VcColors.Primary) }
                    }
                }
            }
        }
    }
}

/** Reports the user has sent and their review status. */
@Composable
fun MyReportsScreen(onBack: () -> Unit) {
    val container = appContainer()
    var list by remember { mutableStateOf<List<ReportSummary>?>(null) }
    LaunchedEffect(Unit) { list = runCatching { container.safety.myReports() }.getOrDefault(emptyList()) }
    val fmt = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    Column(Modifier.fillMaxSize().background(VcColors.Background)) {
        GradientTopBar("My reports", onBack)
        val items = list
        if (items != null && items.isEmpty()) {
            EmptyState(Icons.Outlined.Flag, "No reports", "Reports you send are reviewed by our team. You'll see their status here.")
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(items.orEmpty(), key = { it.id }) { r ->
                VcCard {
                    Text(r.reportedName, style = MaterialTheme.typography.titleSmall)
                    Text(r.reason, style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
                    Text("${r.status} · ${fmt.format(Date(r.createdAtEpochMs))}", style = MaterialTheme.typography.labelSmall, color = VcColors.Primary)
                }
            }
        }
    }
}
