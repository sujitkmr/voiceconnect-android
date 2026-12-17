package com.voiceconnect.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voiceconnect.core.model.Language
import com.voiceconnect.core.model.Profile
import com.voiceconnect.app.ui.theme.VcColors

val CardShape = RoundedCornerShape(20.dp)

@Composable
fun VcCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    background: Color = Color.White,
    borderColor: Color = VcColors.CardBorder,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.pressable(pressedScale = 0.98f, onClick = onClick) else Modifier)
            .clip(CardShape)
            .background(background)
            .border(1.dp, borderColor, CardShape)
            .padding(14.dp),
        content = content,
    )
}

/**
 * Discovery card from the references: avatar with online dot, name, age, verified tick, city,
 * language pill, then the per-minute rate and a Call button on the right.
 */
@Composable
fun ProfileCard(
    profile: Profile,
    onOpen: () -> Unit,
    onCall: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val firstLanguage = profile.languages.firstOrNull()?.let { Language.fromCode(it)?.displayName ?: it }
    Row(
        modifier
            .fillMaxWidth()
            .pressable(pressedScale = 0.98f, onClick = onOpen)
            .clip(CardShape)
            .background(Color.White)
            .border(1.dp, VcColors.CardBorder, CardShape)
            .padding(12.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ProfileAvatar(profile.avatarUrl, profile.displayName, profile.id, profile.isOnline)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    profile.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = VcColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                AgeBadge(profile.age)
                if (profile.isVerified) {
                    Spacer(Modifier.width(6.dp))
                    VerifiedTick()
                }
                if (profile.ratingAverage != null) {
                    Spacer(Modifier.width(6.dp))
                    RatingTag(profile.ratingAverage, profile.ratingCount, showCount = false)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.LocationOn, contentDescription = null, tint = VcColors.Primary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    "${profile.city}, ${profile.state}",
                    style = MaterialTheme.typography.bodySmall,
                    color = VcColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (firstLanguage != null) {
                Spacer(Modifier.height(6.dp))
                LanguagePill(firstLanguage)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (profile.ratePerMinuteChips > 0) RatePill(profile.ratePerMinuteChips)
            CallPillButton(
                onClick = onCall,
                icon = Icons.Filled.Call,
                label = "Call",
                enabled = profile.isOnline,
                modifier = Modifier.semantics { contentDescription = "Call ${profile.displayName}" },
            )
        }
    }
}

@Composable
fun RatePill(chipsPerMinute: Int) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(VcColors.Lavender)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics(mergeDescendants = true) { contentDescription = "$chipsPerMinute chips per minute" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoinDot(14.dp)
        Spacer(Modifier.width(4.dp))
        Text("$chipsPerMinute/min", style = MaterialTheme.typography.labelLarge, color = VcColors.TextPrimary)
    }
}

/** Small gold coin used wherever chips are shown. */
@Composable
fun CoinDot(size: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(VcColors.Coin)
            .border(1.5.dp, Color(0xFFE09A00), CircleShape),
    )
}

/** A settings row with an icon, title, optional subtitle and either a switch or a chevron. */
@Composable
fun SettingRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    checked: Boolean? = null,
    onCheckedChange: ((Boolean) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    tint: Color = VcColors.PrimaryDark,
    trailingText: String? = null,
) {
    val clickModifier = when {
        checked != null && onCheckedChange != null -> Modifier.pressable(role = Role.Switch, pressedScale = 0.98f) { onCheckedChange(!checked) }
        onClick != null -> Modifier.pressable(pressedScale = 0.98f, onClick = onClick)
        else -> Modifier
    }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .border(1.dp, VcColors.CardBorder, RoundedCornerShape(16.dp))
            .then(clickModifier)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(VcColors.Lavender),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = if (tint == VcColors.Danger) VcColors.Danger else VcColors.TextPrimary)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = VcColors.TextSecondary)
        }
        when {
            checked != null -> Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = VcColors.Primary,
                    checkedThumbColor = Color.White,
                    checkedBorderColor = VcColors.Primary,
                    uncheckedTrackColor = VcColors.Lavender,
                    uncheckedThumbColor = Color(0xFF9A82C7),
                    uncheckedBorderColor = Color(0xFF9A82C7),
                ),
            )
            trailingText != null -> Text(trailingText, style = MaterialTheme.typography.labelMedium, color = VcColors.Primary)
            onClick != null -> Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = VcColors.TextSecondary)
        }
    }
}

/** Lavender info strip used for privacy reassurances and disclosures. */
@Composable
fun InfoStrip(icon: ImageVector, text: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(VcColors.Lavender)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = VcColors.Primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = VcColors.PrimaryDark)
    }
}
