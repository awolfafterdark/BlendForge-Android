package com.blendforge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object BlendForgeColors {
    val BgDeep = Color(0xFF121618)
    val BgSurface = Color(0xFF1B2124)
    val BgCard = Color(0xFF222A2E)
    val BgTealTop = Color(0xFF1D4340)
    val BgTealMid = Color(0xFF193030)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentCyanDim = Color(0xFF1A526B)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val BorderSubtle = Color(0xFF2E383D)
    val DangerRed = Color(0xFFEF4444)
    val SuccessGreen = Color(0xFF22C55E)
}

private val DarkStudioScheme = darkColorScheme(
    primary = BlendForgeColors.AccentCyan,
    onPrimary = Color(0xFF06131A),
    secondary = Color(0xFF2DD4BF),
    onSecondary = Color(0xFF051A17),
    background = BlendForgeColors.BgDeep,
    onBackground = BlendForgeColors.TextPrimary,
    surface = BlendForgeColors.BgSurface,
    onSurface = BlendForgeColors.TextPrimary,
    surfaceVariant = BlendForgeColors.BgCard,
    onSurfaceVariant = BlendForgeColors.TextSecondary,
    outline = BlendForgeColors.BorderSubtle,
    error = BlendForgeColors.DangerRed
)

@Composable
fun BlendForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkStudioScheme,
        content = content
    )
}
