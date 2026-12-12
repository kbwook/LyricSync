package com.lyricsync.player.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val displayName: String, val previewColor: Color, val isDark: Boolean) {
    MIDNIGHT("미드나잇", Color(0xFF8C6EFF), true),
    SEPIA("세피아 클래식", Color(0xFFB07D4F), false),
    DARK_SEPIA("다크 세피아", Color(0xFFD4A359), true),
    EMERALD_NOIR("에메랄드 느와르", Color(0xFF34D399), true),
    ROSE_VELVET("로즈 벨벳", Color(0xFFF472B6), true),
    PURE_LIGHT("퓨어 라이트", Color(0xFF6366F1), false);

    companion object {
        fun fromName(name: String?): AppThemeMode {
            return entries.firstOrNull { it.name == name } ?: MIDNIGHT
        }
    }
}

val DeepBg = Color(0xFF0E0D16)
val SurfaceDark = Color(0xFF171625)
val SurfaceVariantDark = Color(0xFF232136)
val PrimaryViolet = Color(0xFF8C6EFF)
val SecondaryCyan = Color(0xFF38BDF8)
val AccentAmber = Color(0xFFFBBF24)
val TextPrimary = Color(0xFFF5F4FA)
val TextSecondary = Color(0xFFA09DB8)

private val MidnightScheme = darkColorScheme(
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

// 따뜻한 빈티지 페이퍼 & 브론즈 에스프레소 감성의 세피아 클래식 테마
private val SepiaLightScheme = lightColorScheme(
    primary = Color(0xFF8B5A2B),
    onPrimary = Color(0xFFFFFBF2),
    secondary = Color(0xFFA66E38),
    onSecondary = Color(0xFFFFFBF2),
    tertiary = Color(0xFF6D4C2F),
    background = Color(0xFFF4ECD8),
    onBackground = Color(0xFF2E2218),
    surface = Color(0xFFEDE2C8),
    onSurface = Color(0xFF2E2218),
    surfaceVariant = Color(0xFFE3D5B7),
    onSurfaceVariant = Color(0xFF6B5744)
)

// 어두운 환경에서 눈이 편안한 고급 다크 세피아 (에스프레소 & 샴페인 골드)
private val DarkSepiaScheme = darkColorScheme(
    primary = Color(0xFFD4A359),
    onPrimary = Color(0xFF1C140B),
    secondary = Color(0xFFE2BE82),
    onSecondary = Color(0xFF1C140B),
    tertiary = Color(0xFFC2824E),
    background = Color(0xFF16110C),
    onBackground = Color(0xFFF3E9D9),
    surface = Color(0xFF211A13),
    onSurface = Color(0xFFF3E9D9),
    surfaceVariant = Color(0xFF2F251B),
    onSurfaceVariant = Color(0xFFB5A38E)
)

// 딥 포레스트 & 에메랄드 느와르
private val EmeraldNoirScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF052018),
    secondary = Color(0xFF6EE7B7),
    onSecondary = Color(0xFF052018),
    tertiary = Color(0xFFFBBF24),
    background = Color(0xFF0B1412),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF12211D),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF1B302B),
    onSurfaceVariant = Color(0xFF94B5A9)
)

// 딥 버건디 & 로즈 골드 벨벳
private val RoseVelvetScheme = darkColorScheme(
    primary = Color(0xFFF472B6),
    onPrimary = Color(0xFF260919),
    secondary = Color(0xFFFDA4AF),
    onSecondary = Color(0xFF260919),
    tertiary = Color(0xFFFCD34D),
    background = Color(0xFF170D13),
    onBackground = Color(0xFFFDF2F8),
    surface = Color(0xFF24151E),
    onSurface = Color(0xFFFDF2F8),
    surfaceVariant = Color(0xFF331E2A),
    onSurfaceVariant = Color(0xFFC4A0B4)
)

// 깔끔한 화이트/아이보리 퓨어 라이트
private val PureLightScheme = lightColorScheme(
    primary = Color(0xFF5B5CE6),
    onPrimary = Color.White,
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    tertiary = Color(0xFFD97706),
    background = Color(0xFFF8F9FC),
    onBackground = Color(0xFF181826),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF181826),
    surfaceVariant = Color(0xFFECEEF6),
    onSurfaceVariant = Color(0xFF5E607A)
)

@Composable
fun LyricSyncTheme(
    themeMode: AppThemeMode = AppThemeMode.MIDNIGHT,
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        AppThemeMode.MIDNIGHT -> MidnightScheme
        AppThemeMode.SEPIA -> SepiaLightScheme
        AppThemeMode.DARK_SEPIA -> DarkSepiaScheme
        AppThemeMode.EMERALD_NOIR -> EmeraldNoirScheme
        AppThemeMode.ROSE_VELVET -> RoseVelvetScheme
        AppThemeMode.PURE_LIGHT -> PureLightScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        content = content
    )
}
