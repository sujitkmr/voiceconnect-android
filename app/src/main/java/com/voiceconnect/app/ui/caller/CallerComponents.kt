package com.voiceconnect.app.ui.caller

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.voiceconnect.app.ui.components.Avatar
import com.voiceconnect.app.ui.components.LogoMark
import com.voiceconnect.app.ui.components.pressable
import com.voiceconnect.app.ui.theme.VcColors
import com.voiceconnect.core.model.Language
import com.voiceconnect.core.model.Presence
import com.voiceconnect.core.model.Profile
import java.util.Locale

/** Rupee amount with paise, e.g. ₹91.00. Callers see their balance in rupees (1 chip = ₹1). */
fun rupees(amount: Int): String = "₹" + String.format(Locale.ENGLISH, "%,d.00", amount)

fun presenceColor(p: Presence): Color = when (p) {
    Presence.ONLINE -> VcColors.Online
    Presence.BUSY -> VcColors.Warning
    Presence.OFFLINE -> VcColors.Offline
}

/** Caller home header: logo, ₹ balance with +, profile photo. */
@Composable
fun CallerHeader(balance: Int, avatarUrl: String?, userId: String, userName: String, onAddBalance: () -> Unit, onProfile: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LogoMark(size = 30.dp, tint = VcColors.Primary)
        Spacer(Modifier.width(8.dp))
        Text("VoiceConnect", style = MaterialTheme.typography.titleLarge, color = VcColors.Primary, maxLines = 1, modifier = Modifier.weight(1f))
        Row(
            Modifier
                .pressable(onClick = onAddBalance)
                .clip(CircleShape)
                .background(VcColors.buttonBrush)
                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                .testTag("balancePill")
                .semantics { contentDescription = "Balance ${rupees(balance)}. Add balance" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(rupees(balance), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.width(6.dp))
            Box(Modifier.size(22.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = VcColors.Primary, modifier = Modifier.size(16.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(38.dp).clip(CircleShape).border(2.dp, VcColors.LavenderStrong, CircleShape).clickable(onClick = onProfile).semantics { contentDescription = "Your profile" }) {
            Avatar(url = avatarUrl, name = userName, seed = userId, size = 38.dp)
        }
    }
}

/** Plain light top bar for caller screens: back arrow, title, optional trailing content. */
@Composable
fun LightTopBar(title: String, onBack: (() -> Unit)?, trailing: @Composable (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp).height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = VcColors.TextPrimary) }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, color = VcColors.TextPrimary, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Outlined pill button used in top bars ("Transactions"). */
@Composable
fun OutlinePill(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector?, onClick: () -> Unit) {
    Row(
        Modifier
            .clip(CircleShape)
            .border(1.5.dp, VcColors.Primary, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = VcColors.Primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = VcColors.Primary, style = MaterialTheme.typography.labelLarge)
    }
}

/** Photo with a presence dot and an Online / Busy / Offline tag under it. */
@Composable
fun PresenceAvatar(p: Profile, size: Dp = 60.dp) {
    val presence = p.presence
    val color = presenceColor(presence)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            Avatar(p.avatarUrl, p.displayName, p.id, size)
            Box(
                Modifier.align(Alignment.TopEnd).offset(x = (-2).dp, y = 2.dp).size(12.dp).clip(CircleShape).background(Color.White).padding(2.dp).clip(CircleShape).background(color),
            )
        }
        Text(
            presence.label,
            color = if (presence == Presence.OFFLINE) VcColors.TextSecondary else color,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .offset(y = (-6).dp)
                .clip(CircleShape)
                .background(Color.White)
                .border(1.dp, color, CircleShape)
                .padding(horizontal = 8.dp, vertical = 1.dp),
        )
    }
}

/** Call button: purple when they can take calls, soft purple when offline. */
@Composable
fun CallNowButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .pressable(enabled = enabled, onClick = onClick)
            .clip(CircleShape)
            .background(if (enabled) VcColors.buttonBrush else VcColors.buttonDisabledBrush)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Call, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text("Call Now", color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

private fun languagesLine(codes: List<String>): String =
    codes.take(2).joinToString(" · ") { Language.fromCode(it)?.displayName ?: it }

/** Listener card on caller Home. */
@Composable
fun ListenerCard(p: Profile, onOpen: () -> Unit, onCall: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .border(1.dp, VcColors.CardBorder, RoundedCornerShape(20.dp))
                .clickable(onClick = onOpen)
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    PresenceAvatar(p)
                    p.ratingAverage?.let {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Star, contentDescription = null, tint = VcColors.Gold, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(2.dp))
                            Text(String.format(Locale.ENGLISH, "%.1f", it), fontSize = 12.sp, color = VcColors.TextSecondary)
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.displayName, style = MaterialTheme.typography.titleMedium, color = VcColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(" · ${p.age} Y", fontSize = 13.sp, color = VcColors.TextSecondary)
                    }
                    Text(p.city, style = MaterialTheme.typography.bodyMedium, color = VcColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (p.category.isNotBlank()) Text(p.category, style = MaterialTheme.typography.bodySmall, color = VcColors.AgeBadgeText, fontWeight = FontWeight.SemiBold)
                    Text("₹${p.ratePerMinuteChips}/min", style = MaterialTheme.typography.titleSmall, color = VcColors.TextPrimary)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(languagesLine(p.languages), fontSize = 12.sp, color = VcColors.TextSecondary, maxLines = 1)
                    CallNowButton(enabled = p.presence != Presence.OFFLINE, onClick = onCall, modifier = Modifier.testTag("call_${p.id}"))
                }
            }
            if (p.bio.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text("\"${p.bio}\"", fontStyle = FontStyle.Italic, fontSize = 13.sp, color = VcColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (p.isStar) StarRibbon(Modifier.align(Alignment.TopStart))
    }
}

@Composable
private fun StarRibbon(modifier: Modifier) {
    Box(modifier.size(46.dp).clip(RoundedCornerShape(topStart = 20.dp))) {
        Text(
            "Star",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .offset(x = (-14).dp, y = 8.dp)
                .rotate(-45f)
                .width(70.dp)
                .background(VcColors.goldBrush)
                .padding(vertical = 1.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
