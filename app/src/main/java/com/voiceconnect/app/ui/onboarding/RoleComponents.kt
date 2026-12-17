package com.voiceconnect.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.ui.components.CoinDot
import com.voiceconnect.app.ui.components.pressable
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.domain.ListenerRate
import com.voiceconnect.core.model.UserRole

/**
 * "I want to listen / I want to call" at sign-up. Anyone can pick either role; it isn't tied to gender.
 * The choice is locked once saved, so the copy says so up front.
 */
@Composable
fun RolePicker(selected: UserRole?, onSelect: (UserRole) -> Unit, error: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RoleCard(
                icon = Icons.Filled.Headphones,
                title = "I want to listen",
                subtitle = "Take calls, set your rate and earn",
                selected = selected == UserRole.LISTENER,
                onClick = { onSelect(UserRole.LISTENER) },
                modifier = Modifier.weight(1f),
            )
            RoleCard(
                icon = Icons.Filled.RecordVoiceOver,
                title = "I want to talk",
                subtitle = "Recharge chips and call listeners",
                selected = selected == UserRole.CALLER,
                onClick = { onSelect(UserRole.CALLER) },
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            error ?: "You can't change this later.",
            style = MaterialTheme.typography.bodySmall,
            color = if (error != null) VcColors.Danger else VcColors.TextSecondary,
        )
    }
}

@Composable
private fun RoleCard(icon: ImageVector, title: String, subtitle: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Box(modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .pressable(role = Role.RadioButton, onClick = onClick)
                .background(if (selected) Color(0xFFF6F0FF) else Color.White)
                .border(if (selected) 2.dp else 1.dp, if (selected) VcColors.Primary else VcColors.CardBorder, shape)
                .semantics { this.selected = selected }
                .padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(if (selected) VcColors.buttonBrush else VcColors.softBrush), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = if (selected) Color.White else VcColors.Primary, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.height(8.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
        if (selected) {
            Icon(
                Icons.Filled.CheckCircle, contentDescription = null, tint = VcColors.Primary,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(20.dp),
            )
        }
    }
}

/** Listener's per-minute rate, in chips. 1 chip is ₹1 before the recharge bonus. */
@Composable
fun RateStepper(rate: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White)
            .border(1.dp, VcColors.CardBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoinDot(26.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("$rate chips per minute", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
            Text("Callers pay this while you talk", style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
        }
        StepButton(Icons.Filled.Remove, "Lower rate", enabled = rate > ListenerRate.MIN) { onChange(rate - 1) }
        Spacer(Modifier.width(8.dp))
        StepButton(Icons.Filled.Add, "Raise rate", enabled = rate < ListenerRate.MAX) { onChange(rate + 1) }
    }
}

@Composable
private fun StepButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .pressable(enabled = enabled, onClick = onClick)
            .background(if (enabled) VcColors.Lavender else VcColors.Background),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = if (enabled) VcColors.Primary else VcColors.Offline)
    }
}
