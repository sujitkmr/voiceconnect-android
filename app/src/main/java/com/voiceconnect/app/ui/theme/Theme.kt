package com.voiceconnect.app.ui.theme

import com.voiceconnect.app.R

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = VcColors.Primary,
    onPrimary = androidx.compose.ui.graphics.Color.White,
    primaryContainer = VcColors.Lavender,
    onPrimaryContainer = VcColors.PrimaryDark,
    secondary = VcColors.Gold,
    onSecondary = VcColors.PrimaryDark,
    tertiary = VcColors.GoldDeep,
    background = VcColors.Background,
    onBackground = VcColors.TextPrimary,
    surface = VcColors.Card,
    onSurface = VcColors.TextPrimary,
    surfaceVariant = VcColors.Lavender,
    onSurfaceVariant = VcColors.TextSecondary,
    outline = VcColors.CardBorder,
    outlineVariant = VcColors.CardBorder,
    error = VcColors.Danger,
    // Material's default grey-lilac surfaces (dialogs, date picker, menus, sheets) replaced with the brand's.
    surfaceTint = VcColors.Primary,
    surfaceBright = VcColors.Card,
    surfaceDim = VcColors.LavenderStrong,
    surfaceContainerLowest = VcColors.Card,
    surfaceContainerLow = VcColors.Card,
    surfaceContainer = VcColors.Card,
    surfaceContainerHigh = VcColors.Card,
    surfaceContainerHighest = VcColors.Lavender,
    secondaryContainer = VcColors.Lavender,
    onSecondaryContainer = VcColors.PrimaryDark,
    tertiaryContainer = VcColors.GoldLight,
    onTertiaryContainer = VcColors.PrimaryDark,
    inverseSurface = VcColors.PrimaryDark,
    inverseOnSurface = androidx.compose.ui.graphics.Color.White,
    inversePrimary = VcColors.GoldLight,
)

@OptIn(ExperimentalTextApi::class)
private fun playfair(w: Int) = Font(R.font.playfair_display, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

@OptIn(ExperimentalTextApi::class)
private fun manrope(w: Int) = Font(R.font.manrope, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Elegant serif for titles. */
val Playfair = FontFamily(playfair(500), playfair(600), playfair(700))

/** Clean, modern sans for everything people read and tap. */
val Manrope = FontFamily(manrope(400), manrope(500), manrope(600), manrope(700), manrope(800))

private val VcTypography = Typography(
    displaySmall = TextStyle(fontFamily = Playfair, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 40.sp),
    headlineMedium = TextStyle(fontFamily = Playfair, fontSize = 28.sp, fontWeight = FontWeight.Bold, lineHeight = 34.sp),
    headlineSmall = TextStyle(fontFamily = Playfair, fontSize = 25.sp, fontWeight = FontWeight.Bold, lineHeight = 31.sp),
    titleLarge = TextStyle(fontFamily = Playfair, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = Manrope, fontSize = 17.sp, fontWeight = FontWeight.Bold, lineHeight = 23.sp),
    titleSmall = TextStyle(fontFamily = Manrope, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = Manrope, fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontFamily = Manrope, fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = Manrope, fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Manrope, fontSize = 16.sp, fontWeight = FontWeight.Bold, lineHeight = 20.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontFamily = Manrope, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = Manrope, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, lineHeight = 14.sp, letterSpacing = 0.4.sp),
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
