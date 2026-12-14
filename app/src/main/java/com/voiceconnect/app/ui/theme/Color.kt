package com.voiceconnect.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object VcColors {
    val Primary = Color(0xFF4A1D96)
    val PrimaryDark = Color(0xFF2E0F66)
    val HeaderStart = Color(0xFF3A1478)
    val HeaderEnd = Color(0xFF1E0B45)
    val Background = Color(0xFFF8F5FB)
    val Lavender = Color(0xFFF0E9FA)
    val LavenderStrong = Color(0xFFE3D7F5)
    val Card = Color(0xFFFFFFFF)
    val CardBorder = Color(0xFFEDE5F7)
    val TextPrimary = Color(0xFF1A1030)
    val TextSecondary = Color(0xFF5E5878)
    val AgeBadgeBg = Color(0xFFFCE4EE)
    val AgeBadgeText = Color(0xFFC2185B)
    val Online = Color(0xFF22C55E)
    // Muted brand purple instead of grey, so "offline" and "can't press" still look on-theme.
    val Offline = Color(0xFFAE9ECF)
    val Verified = Color(0xFF3B82F6)
    val Danger = Color(0xFFEF4444)
    val Success = Color(0xFF16A34A)
    val Warning = Color(0xFFF59E0B)
    val Gold = Color(0xFFC9A24B)
    val GoldLight = Color(0xFFE8CF8F)
    val GoldDeep = Color(0xFF9C7A2E)
    val Coin = Gold
    val CallTop = Color(0xFF2A0E5C)
    val CallBottom = Color(0xFF0D0A24)

    val headerBrush = Brush.linearGradient(listOf(HeaderStart, HeaderEnd))
    val buttonBrush = Brush.horizontalGradient(listOf(Color(0xFF5B2AA6), PrimaryDark))
    /** Disabled buttons stay purple (lighter), never grey, so the screen keeps the brand look. */
    val buttonDisabledBrush = Brush.horizontalGradient(listOf(Color(0xFFB7A2DC), Color(0xFF9A82C7)))
    val callBrush = Brush.verticalGradient(listOf(CallTop, CallBottom))
    val goldBrush = Brush.linearGradient(listOf(GoldLight, Gold, GoldDeep))
    val softBrush = Brush.verticalGradient(listOf(Color(0xFFF3ECFF), Background))

    /** Placeholder avatar gradients, picked by a stable hash of the user ID. */
    val avatarGradients = listOf(
        listOf(Color(0xFFF9D5E5), Color(0xFFE9D5FF)),
        listOf(Color(0xFFE0E7FF), Color(0xFFDDD6FE)),
        listOf(Color(0xFFFDE68A), Color(0xFFFBCFE8)),
        listOf(Color(0xFFD1FAE5), Color(0xFFE0E7FF)),
        listOf(Color(0xFFFFE4E6), Color(0xFFEDE9FE)),
    )
}
