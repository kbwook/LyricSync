package com.lyricsync.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val DeepBg = Color(0xFF0E0D16)
val SurfaceDark = Color(0xFF171625)
val SurfaceVariantDark = Color(0xFF232136)
val PrimaryViolet = Color(0xFF8C6EFF)
val SecondaryCyan = Color(0xFF38BDF8)
val AccentAmber = Color(0xFFFBBF24)
val TextPrimary = Color(0xFFF5F4FA)
val TextSecondary = Color(0xFFA09DB8)

private val LyricSyncDarkScheme = darkColorScheme(
    primary = PrimaryViolet,
    onPrimary = Color.White,
    secondary = SecondaryCyan,
    onSecondary = Color(0xFF06202B),
    tertiary = AccentAmber,
    background = DeepBg,
    onBackground = TextPrimary,
    surface = SurfaceDark,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = TextSecondary
)

@Composable
fun LyricSyncTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LyricSyncDarkScheme,
        content = content
    )
}
