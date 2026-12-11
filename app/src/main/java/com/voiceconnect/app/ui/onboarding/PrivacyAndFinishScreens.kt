package com.voiceconnect.app.ui.onboarding

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.ui.components.FieldLabel
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.SettingRow
import com.voiceconnect.app.ui.components.VcCard
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.model.CallPermission
import com.voiceconnect.core.model.PrivacySettings

enum class LegalDoc(val title: String, val asset: String) {
    TERMS("Terms of Service", "legal/terms.md"),
    PRIVACY("Privacy Policy", "legal/privacy.md"),
    GUIDELINES("Community Guidelines", "legal/guidelines.md"),
    REFUNDS("Payments and Refunds", "legal/refunds.md"),
}

/** O9 Privacy settings and consent. Nothing is pre-ticked. */
@Composable
fun PrivacyConsentScreen(
    vm: OnboardingViewModel,
    state: OnboardingState,
    onBack: () -> Unit,
    onOpenLegal: (LegalDoc) -> Unit,
    onDone: () -> Unit,
) {
    OnboardingScaffold(
        title = "Privacy and community rules",
        subtitle = "You can change these settings any time in Profile.",
        step = 7,
        onBack = onBack,
        error = state.error,
        onErrorShown = vm::clearError,
        bottom = { PrimaryButton("Complete registration", { vm.complete(onDone) }, loading = state.loading, enabled = state.allConsents) },
    ) {
        PrivacySettingsBlock(state.privacy, vm::updatePrivacy)
        Spacer(Modifier.width(1.dp))
        FieldLabel("Please read and accept", required = true)
        ConsentRow(state.acceptedTerms, vm::setTerms, "I accept the ", "Terms of Service") { onOpenLegal(LegalDoc.TERMS) }
        ConsentRow(state.acceptedPrivacy, vm::setPrivacyAccepted, "I have read the ", "Privacy Policy") { onOpenLegal(LegalDoc.PRIVACY) }
        ConsentRow(state.acceptedGuidelines, vm::setGuidelines, "I will follow the ", "Community Guidelines") { onOpenLegal(LegalDoc.GUIDELINES) }
        Text(
            "Sexual talk, asking for money or contact details, and harassment lead to removal.",
            style = MaterialTheme.typography.bodySmall,
            color = VcColors.TextSecondary,
        )
    }
}

/** Shared between onboarding and Profile > Privacy settings. */
@Composable
fun PrivacySettingsBlock(p: PrivacySettings, onChange: (PrivacySettings) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            SettingRow(
                Icons.Outlined.Call, "Who can call me",
                subtitle = "Only applies when you're available for calls",
                trailingText = p.whoCanCallMe.label,
                onClick = { menu = true },
            )
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                CallPermission.entries.forEach { c ->
                    DropdownMenuItem(text = { Text(c.label) }, onClick = { onChange(p.copy(whoCanCallMe = c)); menu = false })
                }
            }
        }
        SettingRow(Icons.Outlined.Call, "Available for calls", subtitle = "Show my profile in Discover", checked = p.availableForCalls, onCheckedChange = { onChange(p.copy(availableForCalls = it)) })
        SettingRow(Icons.Outlined.Circle, "Show my online status", checked = p.showOnlineStatus, onCheckedChange = { onChange(p.copy(showOnlineStatus = it)) })
        SettingRow(Icons.Outlined.Notifications, "Call and account notifications", checked = p.allowNotifications, onCheckedChange = { onChange(p.copy(allowNotifications = it)) })
        SettingRow(Icons.Outlined.Flag, "Block and report", subtitle = "Available on every profile and call")
    }
}

@Composable
private fun ConsentRow(checked: Boolean, onChange: (Boolean) -> Unit, lead: String, link: String, onOpen: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onChange, colors = CheckboxDefaults.colors(checkedColor = VcColors.Primary))
        Text(
            buildAnnotatedString {
                append(lead)
                withStyle(SpanStyle(color = VcColors.Primary, fontWeight = FontWeight.SemiBold)) { append(link) }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = VcColors.TextPrimary,
            modifier = Modifier
                .weight(1f)
                .clickable(role = Role.Button, onClickLabel = "Read $link", onClick = onOpen)
                .padding(vertical = 10.dp),
        )
    }
}

/** O10 All set. */
@Composable
fun AllSetScreen(state: OnboardingState, onHome: () -> Unit) {
    OnboardingScaffold(
        title = "You're all set!",
        subtitle = "Your profile is under review. We'll notify you when it's approved, usually within 24 hours.",
        step = null,
        onBack = null,
        hero = Icons.Filled.GppGood,
        bottom = { PrimaryButton("Go to Home", onHome) },
    ) {
        VcCard {
            Text("Your settings", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
            Spacer(Modifier.width(1.dp))
            SummaryLine("Who can call me", state.privacy.whoCanCallMe.label)
            SummaryLine("Available for calls", if (state.privacy.availableForCalls) "Yes" else "No")
            SummaryLine("Show online status", if (state.privacy.showOnlineStatus) "Yes" else "No")
            SummaryLine("Notifications", if (state.privacy.allowNotifications) "Yes" else "No")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Favorite, contentDescription = null, tint = VcColors.Primary)
            Spacer(Modifier.width(6.dp))
            Text("Welcome to VoiceConnect!", style = MaterialTheme.typography.titleSmall, color = VcColors.Primary)
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextPrimary)
    }
}
