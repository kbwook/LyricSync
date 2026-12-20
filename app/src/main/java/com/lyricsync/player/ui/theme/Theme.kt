package com.lyricsync.player.ui.theme

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/**
 * 상용 프리미엄 음악 앱(Tidal, Spotify, Apple Music, 하이파이 오디오, 세피아 페이퍼) 레퍼런스 기반 6종 스킨 테마.
 */
enum class AppThemeMode(
    val displayName: String,
    val subtitle: String,
    val bgPreview: Color,
    val surfacePreview: Color,
    val accentPreview: Color,
    val isDark: Boolean
) {
    OBSIDIAN_PRO(
        displayName = "옵시디언 OLED",
        subtitle = "Tidal · Hi-Res 블랙",
        bgPreview = Color(0xFF08090C),
        surfacePreview = Color(0xFF14171F),
        accentPreview = Color(0xFF00D4FF),
        isDark = true
    ),
    APPLE_CRIMSON(
        displayName = "크림슨 다크",
        subtitle = "Apple Music 스타일",
        bgPreview = Color(0xFF0F0F12),
        surfacePreview = Color(0xFF1C1C22),
        accentPreview = Color(0xFFFA2D48),
        isDark = true
    ),
    SPOTIFY_CARBON(
        displayName = "카본 그린",
        subtitle = "Spotify 스타일",
        bgPreview = Color(0xFF121212),
        surfacePreview = Color(0xFF212121),
        accentPreview = Color(0xFF1DB954),
        isDark = true
    ),
    ESPRESSO_GOLD(
        displayName = "에스프레소 골드",
        subtitle = "하이파이 럭셔리 다크",
        bgPreview = Color(0xFF13100D),
        surfacePreview = Color(0xFF211B15),
        accentPreview = Color(0xFFE0B066),
        isDark = true
    ),
    SEPIA_LUXE(
        displayName = "세피아 럭스",
        subtitle = "따뜻한 아이보리 · 코퍼",
        bgPreview = Color(0xFFF8F3E6),
        surfacePreview = Color(0xFFEDE4CE),
        accentPreview = Color(0xFF9A5B25),
        isDark = false
    ),
    NORDIC_LIGHT(
        displayName = "노르딕 라이트",
        subtitle = "클린 화이트 미니멀",
        bgPreview = Color(0xFFFFFFFF),
        surfacePreview = Color(0xFFF2F3F7),
        accentPreview = Color(0xFFE11D48),
        isDark = false
    );

    companion object {
        fun fromName(name: String?): AppThemeMode {
            // 이전 버전 테마 이름 호환 매핑
            return when (name) {
                "MIDNIGHT" -> OBSIDIAN_PRO
                "SEPIA" -> SEPIA_LUXE
                "DARK_SEPIA" -> ESPRESSO_GOLD
                "EMERALD_NOIR" -> SPOTIFY_CARBON
                "ROSE_VELVET" -> APPLE_CRIMSON
                "PURE_LIGHT" -> NORDIC_LIGHT
                else -> entries.firstOrNull { it.name == name } ?: OBSIDIAN_PRO
            }
        }
    }
}

private val ObsidianProScheme = darkColorScheme(
    primary = Color(0xFF00D4FF),
    onPrimary = Color(0xFF001F28),
    secondary = Color(0xFF7DD3FC),
    onSecondary = Color(0xFF05202C),
    tertiary = Color(0xFFF59E0B),
    background = Color(0xFF08090C),
    onBackground = Color(0xFFF7F8FA),
    surface = Color(0xFF101218),
    onSurface = Color(0xFFF7F8FA),
    surfaceVariant = Color(0xFF1A1E28),
    onSurfaceVariant = Color(0xFF9CA3AF)
)

private val AppleCrimsonScheme = darkColorScheme(
    primary = Color(0xFFFA2D48),
    onPrimary = Color.White,
    secondary = Color(0xFFFF6B81),
    onSecondary = Color(0xFF2B070E),
    tertiary = Color(0xFFFFB020),
    background = Color(0xFF0F0F12),
    onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF18181D),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF24242C),
    onSurfaceVariant = Color(0xFFA1A1AA)
)

private val SpotifyCarbonScheme = darkColorScheme(
    primary = Color(0xFF1DB954),
    onPrimary = Color(0xFF041D0C),
    secondary = Color(0xFF4ADE80),
    onSecondary = Color(0xFF041D0C),
    tertiary = Color(0xFFFBBF24),
    background = Color(0xFF121212),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF181818),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF282828),
    onSurfaceVariant = Color(0xFFB3B3B3)
)

private val EspressoGoldScheme = darkColorScheme(
    primary = Color(0xFFE0B066),
    onPrimary = Color(0xFF1C1308),
    secondary = Color(0xFFF0CFA0),
    onSecondary = Color(0xFF1C1308),
    tertiary = Color(0xFFC97A4B),
    background = Color(0xFF13100D),
    onBackground = Color(0xFFF6EFE4),
    surface = Color(0xFF1C1712),
    onSurface = Color(0xFFF6EFE4),
    surfaceVariant = Color(0xFF2A221B),
    onSurfaceVariant = Color(0xFFB8A894)
)

private val SepiaLuxeScheme = lightColorScheme(
    primary = Color(0xFF9A5B25),
    onPrimary = Color(0xFFFFFBF4),
    secondary = Color(0xFFB8763C),
    onSecondary = Color(0xFFFFFBF4),
    tertiary = Color(0xFF70421D),
    background = Color(0xFFF8F3E6),
    onBackground = Color(0xFF2B2118),
    surface = Color(0xFFF1E9D6),
    onSurface = Color(0xFF2B2118),
    surfaceVariant = Color(0xFFE7DCC3),
    onSurfaceVariant = Color(0xFF6B5A49)
)

private val NordicLightScheme = lightColorScheme(
    primary = Color(0xFFE11D48),
    onPrimary = Color.White,
    secondary = Color(0xFF2563EB),
    onSecondary = Color.White,
    tertiary = Color(0xFFD97706),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF111318),
    surface = Color(0xFFF7F8FB),
    onSurface = Color(0xFF111318),
    surfaceVariant = Color(0xFFECEEF4),
    onSurfaceVariant = Color(0xFF5F6472)
)

@Composable
fun LyricSyncTheme(
    themeMode: AppThemeMode = AppThemeMode.OBSIDIAN_PRO,
    hideSystemNavBar: Boolean = true,
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        AppThemeMode.OBSIDIAN_PRO -> ObsidianProScheme
        AppThemeMode.APPLE_CRIMSON -> AppleCrimsonScheme
        AppThemeMode.SPOTIFY_CARBON -> SpotifyCarbonScheme
        AppThemeMode.ESPRESSO_GOLD -> EspressoGoldScheme
        AppThemeMode.SEPIA_LUXE -> SepiaLuxeScheme
        AppThemeMode.NORDIC_LIGHT -> NordicLightScheme
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val activity = view.context as? ComponentActivity
            if (activity != null) {
                val transparent = android.graphics.Color.TRANSPARENT
                if (themeMode.isDark) {
                    activity.enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(transparent),
                        navigationBarStyle = SystemBarStyle.dark(transparent)
                    )
                } else {
                    activity.enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(transparent, transparent),
                        navigationBarStyle = SystemBarStyle.light(transparent, transparent)
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    activity.window.isNavigationBarContrastEnforced = false
                }
                val insetsController = WindowCompat.getInsetsController(activity.window, view)
                insetsController.isAppearanceLightStatusBars = !themeMode.isDark
                insetsController.isAppearanceLightNavigationBars = !themeMode.isDark
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                if (hideSystemNavBar) {
                    insetsController.hide(WindowInsetsCompat.Type.navigationBars())
                } else {
                    insetsController.show(WindowInsetsCompat.Type.navigationBars())
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}
