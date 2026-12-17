package com.voiceconnect.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.voiceconnect.app.ui.theme.VcColors

private val HeaderShape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)

/** Home header from the references: logo, name, tagline, bell with count, profile avatar. */
@Composable
fun HomeHeader(
    unreadCount: Int,
    avatarUrl: String?,
    userId: String,
    userName: String,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(HeaderShape)
            .background(VcColors.headerBrush)
            .statusBarsPadding()
            .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Compact (v1.4.0): one line of brand, smaller logo and avatar, so content starts higher on the screen.
        LogoMark(size = 32.dp, tint = Color.White)
        Spacer(Modifier.width(10.dp))
        Text(
            "VoiceConnect",
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onNotifications, modifier = Modifier.semantics { contentDescription = "Notifications, $unreadCount unread" }) {
            BadgedBox(badge = { if (unreadCount > 0) Badge(containerColor = VcColors.Danger) { Text(unreadCount.coerceAtMost(9).toString()) } }) {
                Icon(Icons.Outlined.Notifications, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.width(4.dp))
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .border(2.dp, Color.White, CircleShape)
                .clickable(onClick = onProfile)
                .semantics { contentDescription = "Your profile" },
        ) {
            Avatar(url = avatarUrl, name = userName, seed = userId, size = 36.dp)
        }
    }
}

/** Gradient header for inner screens: back arrow, title and an optional trailing action. */
@Composable
fun GradientTopBar(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(HeaderShape)
            .background(VcColors.headerBrush)
            .statusBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 0.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}
