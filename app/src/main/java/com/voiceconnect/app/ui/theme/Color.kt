package com.voiceconnect.app.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object VcColors {
    val Primary = Color(0xFF6C2BD9)
    val PrimaryDark = Color(0xFF4B1FA8)
    val HeaderStart = Color(0xFF7B3FE4)
    val HeaderEnd = Color(0xFF5A27C9)
    val Background = Color(0xFFF7F4FE)
    val Lavender = Color(0xFFEFE8FD)
    val LavenderStrong = Color(0xFFE2D6FB)
    val Card = Color(0xFFFFFFFF)
    val CardBorder = Color(0xFFECE6F8)
    val TextPrimary = Color(0xFF1E1240)
    val TextSecondary = Color(0xFF5E5878)
    val AgeBadgeBg = Color(0xFFFCE4EE)
    val AgeBadgeText = Color(0xFFC2185B)
    val Online = Color(0xFF22C55E)
    val Offline = Color(0xFF9CA3AF)
    val Verified = Color(0xFF3B82F6)
    val Danger = Color(0xFFEF4444)
    val Success = Color(0xFF16A34A)
    val Warning = Color(0xFFF59E0B)
    val Coin = Color(0xFFF5B301)
    val CallTop = Color(0xFF3A1C8C)
    val CallBottom = Color(0xFF121A4A)

    val headerBrush = Brush.linearGradient(listOf(HeaderStart, HeaderEnd))
    val buttonBrush = Brush.horizontalGradient(listOf(HeaderStart, PrimaryDark))
    val callBrush = Brush.verticalGradient(listOf(CallTop, CallBottom))
    val softBrush = Brush.verticalGradient(listOf(Color(0xFFF3EEFF), Background))

    /** Placeholder avatar gradients, picked by a stable hash of the user ID. */
    val avatarGradients = listOf(
        listOf(Color(0xFFF9D5E5), Color(0xFFE9D5FF)),
        listOf(Color(0xFFE0E7FF), Color(0xFFDDD6FE)),
        listOf(Color(0xFFFDE68A), Color(0xFFFBCFE8)),
        listOf(Color(0xFFD1FAE5), Color(0xFFE0E7FF)),
        listOf(Color(0xFFFFE4E6), Color(0xFFEDE9FE)),
    )
}
