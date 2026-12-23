package com.scramblock.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Palette: obsidian and graphite for calm, ember gold for resolve, red only for danger. */
object Palette {
    val Obsidian = Color(0xFF07090D)
    val Graphite = Color(0xFF10141B)
    val Slate = Color(0xFF171D26)
    val SlateHigh = Color(0xFF1F2733)
    val Line = Color(0xFF283140)
    val Steel = Color(0xFF8A96A8)
    val SteelDim = Color(0xFF5C6778)
    val Bone = Color(0xFFEDEFF3)
    val Gold = Color(0xFFE9B949)
    val GoldDeep = Color(0xFFB8862B)
    val GoldGlow = Color(0x33E9B949)
    val Danger = Color(0xFFFF4D4F)
    val DangerDeep = Color(0xFF7A1518)
    val Calm = Color(0xFF4FD1C5)
    val Success = Color(0xFF5BD68A)
}

private val Scheme = darkColorScheme(
    primary = Palette.Gold,
    onPrimary = Palette.Obsidian,
    secondary = Palette.Calm,
    onSecondary = Palette.Obsidian,
    background = Palette.Obsidian,
    onBackground = Palette.Bone,
    surface = Palette.Graphite,
    onSurface = Palette.Bone,
    surfaceVariant = Palette.Slate,
    onSurfaceVariant = Palette.Steel,
    surfaceContainer = Palette.Graphite,
    surfaceContainerHigh = Palette.Slate,
    surfaceContainerHighest = Palette.SlateHigh,
    outline = Palette.Line,
    outlineVariant = Palette.Line,
    error = Palette.Danger,
    onError = Palette.Bone,
)

private val Sans = FontFamily.SansSerif

val AppTypography = Typography(
    displayLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 56.sp, letterSpacing = (-1.5).sp, lineHeight = 58.sp),
    displayMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Black, fontSize = 40.sp, letterSpacing = (-1).sp, lineHeight = 44.sp),
    headlineLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, letterSpacing = (-0.5).sp, lineHeight = 34.sp),
    headlineMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, letterSpacing = (-0.3).sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    bodyLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 0.6.sp),
    labelMedium = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.8.sp),
    labelSmall = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 1.2.sp),
)

@Composable
fun ScramblockTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = AppTypography, content = content)
}
