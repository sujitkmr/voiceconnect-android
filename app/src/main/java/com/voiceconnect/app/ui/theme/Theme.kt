package com.voiceconnect.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = VcColors.Primary,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = VcColors.Lavender,
    onPrimaryContainer = VcColors.PrimaryDark,
    secondary = VcColors.PrimaryDark,
    background = VcColors.Background,
    onBackground = VcColors.TextPrimary,
    surface = VcColors.Card,
    onSurface = VcColors.TextPrimary,
    surfaceVariant = VcColors.Lavender,
    onSurfaceVariant = VcColors.TextSecondary,
    outline = VcColors.CardBorder,
    outlineVariant = VcColors.CardBorder,
    error = VcColors.Danger,
)

private val VcTypography = Typography(
    headlineSmall = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp),
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp),
)

private val VcShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Light theme by default. Dynamic colour is off so the brand purple stays consistent. */
@Composable
fun VoiceConnectTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LightColors, typography = VcTypography, shapes = VcShapes, content = content)
}
