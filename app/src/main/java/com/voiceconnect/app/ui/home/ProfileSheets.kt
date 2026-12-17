package com.voiceconnect.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.ui.components.AgeBadge
import com.voiceconnect.app.ui.components.Avatar
import com.voiceconnect.app.ui.components.InfoStrip
import com.voiceconnect.app.ui.components.LanguagePill
import com.voiceconnect.app.ui.components.OutlineButton
import com.voiceconnect.app.ui.components.PrimaryButton
import com.voiceconnect.app.ui.components.RatePill
import com.voiceconnect.app.ui.components.StatusPill
import com.voiceconnect.app.ui.components.TextLinkButton
import com.voiceconnect.app.ui.components.VerifiedTick
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.model.Language
import com.voiceconnect.core.model.Profile
import com.voiceconnect.core.payment.CallMeter

/** H2 Profile sheet. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileSheet(
    profile: Profile,
    onDismiss: () -> Unit,
    onCall: () -> Unit,
    onToggleFavourite: () -> Unit,
    onReport: () -> Unit,
    onBlock: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Avatar(profile.avatarUrl, profile.displayName, profile.id, 112.dp)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(profile.displayName, style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
                Spacer(Modifier.width(8.dp))
                AgeBadge(profile.age)
                if (profile.isVerified) { Spacer(Modifier.width(6.dp)); VerifiedTick() }
            }
            Text("${profile.city}, ${profile.state}", style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(profile.isOnline)
                if (profile.ratePerMinuteChips > 0) RatePill(profile.ratePerMinuteChips)
                com.voiceconnect.app.ui.components.RatingTag(profile.ratingAverage, profile.ratingCount)
            }
            if (profile.bio.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Text(profile.bio, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextPrimary, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                profile.languages.forEach { LanguagePill(Language.fromCode(it)?.displayName ?: it) }
                profile.interests.forEach { Text("#$it", style = MaterialTheme.typography.labelMedium, color = VcColors.Primary, modifier = Modifier.padding(4.dp)) }
            }
            Spacer(Modifier.height(20.dp))
            PrimaryButton(if (profile.isOnline) "Call ${profile.displayName}" else "Offline now", onCall, icon = Icons.Filled.Call, enabled = profile.isOnline)
            Spacer(Modifier.height(10.dp))
            OutlineButton(
                if (profile.isFavorite) "Remove from favourites" else "Add to favourites",
                onToggleFavourite,
                icon = if (profile.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
            )
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                TextLinkButton("Report", onReport, color = VcColors.Danger)
                TextLinkButton("Block", onBlock, color = VcColors.Danger)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** C1 Pre-call check: what the call costs before it starts. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreCallSheet(
    profile: Profile,
    balance: Int,
    onDismiss: () -> Unit,
    onStart: () -> Unit,
    onBuyChips: () -> Unit,
) {
    val meter = CallMeter(profile.ratePerMinuteChips)
    val minutes = meter.affordableMinutes(balance)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = Color.White) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(profile.avatarUrl, profile.displayName, profile.id, 80.dp)
            Spacer(Modifier.height(10.dp))
            Text("Call ${profile.displayName}?", style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary)
            Spacer(Modifier.height(16.dp))
            CostLine("Rate", if (profile.ratePerMinuteChips == 0) "Free" else "${profile.ratePerMinuteChips} chips per minute")
            CostLine("Your balance", "$balance chips")
            CostLine("Talk time available", if (minutes == null) "Unlimited" else "$minutes min")
            Spacer(Modifier.height(10.dp))
            if (meter.canStart(balance) && meter.balanceIsLowForCall(balance)) {
                Text(
                    "Only $minutes min of talk time left. Recharge first for a longer call.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VcColors.Warning,
                )
                Spacer(Modifier.height(8.dp))
            }
            InfoStrip(
                Icons.Outlined.Info,
                "Charging starts only when ${profile.displayName} answers, by the whole minute (never per second). " +
                    "We warn you when 2 minutes are left, and the call ends when your chips run out.",
            )
            Spacer(Modifier.height(16.dp))
            if (meter.canStart(balance)) {
                PrimaryButton("Start call", onStart, icon = Icons.Filled.Call)
            } else {
                Text(
                    "You need at least ${profile.ratePerMinuteChips} chips for this call.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = VcColors.Danger,
                )
                Spacer(Modifier.height(10.dp))
                PrimaryButton("Buy chips", onBuyChips)
            }
            TextLinkButton("Not now", onDismiss)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CostLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
    }
}
