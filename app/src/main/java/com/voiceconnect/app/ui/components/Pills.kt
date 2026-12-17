package com.voiceconnect.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.outlined.Language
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
import com.voiceconnect.app.ui.theme.VcColors

@Composable
fun AgeBadge(age: Int) {
    Text(
        age.toString(),
        color = VcColors.AgeBadgeText,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(CircleShape)
            .background(VcColors.AgeBadgeBg)
            .padding(horizontal = 10.dp, vertical = 2.dp),
    )
}

@Composable
fun VerifiedTick(modifier: Modifier = Modifier) {
    Icon(Icons.Filled.Verified, contentDescription = "Verified", tint = VcColors.Verified, modifier = modifier.size(20.dp))
}

@Composable
fun LanguagePill(text: String) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(VcColors.Lavender)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Language, contentDescription = null, tint = VcColors.PrimaryDark, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = VcColors.TextPrimary)
    }
}

/** Selectable chip used for language filters, onboarding languages and interests. */
@Composable
fun SelectChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    leadingText: String? = null,
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 40.dp)
            .clip(CircleShape)
            .background(if (selected) VcColors.Primary else VcColors.Lavender)
            .border(1.dp, if (selected) VcColors.Primary else VcColors.LavenderStrong, CircleShape)
            .clickable(role = Role.Checkbox, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        val fg = if (selected) Color.White else VcColors.TextPrimary
        when {
            selected && leadingIcon == null && leadingText == null ->
                Icon(Icons.Filled.Check, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp).padding(end = 2.dp))
            leadingIcon != null -> Icon(leadingIcon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            leadingText != null -> Text(leadingText, color = fg, style = MaterialTheme.typography.labelLarge)
        }
        if (selected || leadingIcon != null || leadingText != null) Spacer(Modifier.width(6.dp))
        Text(text, color = fg, style = MaterialTheme.typography.labelMedium)
    }
}

/** Pill track with one selected segment (All / Favourites on Home). */
@Composable
fun SegmentedTabs(
    options: List<Pair<String, ImageVector>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(Color.White)
            .border(1.dp, VcColors.CardBorder, CircleShape)
            .padding(5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        options.forEachIndexed { i, (label, icon) ->
            val sel = i == selectedIndex
            Row(
                Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(CircleShape)
                    .background(if (sel) VcColors.buttonBrush else androidx.compose.ui.graphics.SolidColor(VcColors.Lavender))
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .semantics { selected = sel },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, tint = if (sel) Color.White else VcColors.PrimaryDark, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(label, color = if (sel) Color.White else VcColors.PrimaryDark, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun StatusPill(online: Boolean) {
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (online) Color(0xFFDCFCE7) else Color(0xFFF1F1F4))
            .padding(horizontal = 10.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (online) VcColors.Online else VcColors.Offline))
        Spacer(Modifier.width(6.dp))
        Text(if (online) "Online" else "Offline", style = MaterialTheme.typography.labelSmall, color = if (online) VcColors.Success else VcColors.TextSecondary)
    }
}

/** Average caller rating, e.g. "★ 4.6 (12)". Nothing until someone has rated. */
@Composable
fun RatingTag(average: Double?, count: Int, showCount: Boolean = true) {
    if (average == null || count == 0) return
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.material3.Icon(
            androidx.compose.material.icons.Icons.Filled.Star, contentDescription = null,
            tint = VcColors.Gold, modifier = androidx.compose.ui.Modifier.size(16.dp),
        )
        androidx.compose.material3.Text(
            " ${"%.1f".format(average)}" + if (showCount) " ($count)" else "",
            style = androidx.compose.material3.MaterialTheme.typography.labelMedium,
            color = VcColors.TextPrimary,
            modifier = androidx.compose.ui.Modifier.semantics { contentDescription = "Rated ${"%.1f".format(average)} out of 5 by $count callers" },
        )
    }
}
