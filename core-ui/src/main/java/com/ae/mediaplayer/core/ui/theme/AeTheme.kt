package com.ae.mediaplayer.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

object AeColors {
    val BackgroundDeep = Color(0xFF070B14)
    val BackgroundMid = Color(0xFF0D1424)
    val SurfaceGlass = Color(0x99162036)
    val SurfaceGlassElevated = Color(0xCC1E2B45)
    val SurfaceGlassStrong = Color(0xE6141D30)
    val BorderGlass = Color(0x3393C5FD)
    val BorderFocus = Color(0xFF38BDF8)

    val AccentCyan = Color(0xFF38BDF8)
    val AccentIndigo = Color(0xFF818CF8)
    val AccentEmerald = Color(0xFF34D399)
    val AccentAmber = Color(0xFFFBBF24)
    val AccentRose = Color(0xFFFB7185)

    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val BackgroundGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF0B1221),
            Color(0xFF070B14),
            Color(0xFF050810)
        )
    )

    val AccentGradient = Brush.linearGradient(
        colors = listOf(AccentCyan, AccentIndigo)
    )
}

private val AeDarkColorScheme = darkColorScheme(
    primary = AeColors.AccentCyan,
    onPrimary = Color(0xFF06131F),
    secondary = AeColors.AccentIndigo,
    onSecondary = Color(0xFF0B1026),
    tertiary = AeColors.AccentEmerald,
    background = AeColors.BackgroundDeep,
    onBackground = AeColors.TextPrimary,
    surface = AeColors.BackgroundMid,
    onSurface = AeColors.TextPrimary,
    surfaceVariant = Color(0xFF1A2438),
    onSurfaceVariant = AeColors.TextSecondary,
    outline = Color(0xFF2B3A57),
    error = AeColors.AccentRose
)

@Composable
fun AeMediaPlayerTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AeDarkColorScheme,
        content = content
    )
}
