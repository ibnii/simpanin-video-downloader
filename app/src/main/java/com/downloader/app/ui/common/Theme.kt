package com.downloader.app.ui.common

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.downloader.app.core.ThemeMode

/** Colors that Material has no role for. */
data class AppColors(val action: Color, val onAction: Color, val navigationBar: Color, val navigationBorder: Color)

private val LightApp = AppColors(
    action = Color(0xFF1746D1), onAction = Color.White,
    navigationBar = Color.White, navigationBorder = Color.Transparent,
)
// A shadow does not show on a dark screen, so the bar gets an edge instead.
private val DarkApp = AppColors(
    action = Color(0xFF238636), onAction = Color.White,
    navigationBar = Color(0xFF1C232C), navigationBorder = Color(0xFF3D444D),
)

val LocalAppColors = staticCompositionLocalOf { LightApp }

/** Height at the bottom of a tab that the floating tab bar covers. */
val LocalBottomBarSpace = compositionLocalOf { 0.dp }

private val Light = lightColorScheme(
    primary = Color(0xFF1746D1), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE5FF), onPrimaryContainer = Color(0xFF0A2478),
    secondary = Color(0xFF4C5666), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE5FF), onSecondaryContainer = Color(0xFF0A2478),
    tertiary = Color(0xFF0B7A55), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC9F2DF), onTertiaryContainer = Color(0xFF003824),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFFCE0DD), onErrorContainer = Color(0xFF5F120D),
    background = Color.White, onBackground = Color(0xFF12161D),
    surface = Color.White, onSurface = Color(0xFF12161D),
    surfaceVariant = Color(0xFFEEF1F7), onSurfaceVariant = Color(0xFF4C5666),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF8F9FC),
    surfaceContainer = Color(0xFFF3F5FA), surfaceContainerHigh = Color(0xFFEEF1F7),
    surfaceContainerHighest = Color(0xFFE6EAF2),
    outline = Color(0xFF7A8596), outlineVariant = Color(0xFFDDE2EB),
    inverseSurface = Color(0xFF12161D), inverseOnSurface = Color.White, inversePrimary = Color(0xFFA9BDFF),
)

/** GitHub's dark palette (Primer). */
private val Dark = darkColorScheme(
    primary = Color(0xFF4493F8), onPrimary = Color(0xFF0D1117),
    primaryContainer = Color(0xFF1B3254), onPrimaryContainer = Color(0xFFA5D0FF),
    secondary = Color(0xFF9198A1), onSecondary = Color(0xFF0D1117),
    secondaryContainer = Color(0xFF1B3254), onSecondaryContainer = Color(0xFFA5D0FF),
    tertiary = Color(0xFF3FB950), onTertiary = Color(0xFF0D1117),
    tertiaryContainer = Color(0xFF12361E), onTertiaryContainer = Color(0xFFAFF5B4),
    error = Color(0xFFFF7B72), onError = Color(0xFF0D1117),
    errorContainer = Color(0xFF5D1A1A), onErrorContainer = Color(0xFFFFDCD7),
    background = Color(0xFF0D1117), onBackground = Color(0xFFF0F6FC),
    surface = Color(0xFF0D1117), onSurface = Color(0xFFF0F6FC),
    surfaceVariant = Color(0xFF212830), onSurfaceVariant = Color(0xFF9198A1),
    surfaceContainerLowest = Color(0xFF010409), surfaceContainerLow = Color(0xFF151B23),
    surfaceContainer = Color(0xFF151B23), surfaceContainerHigh = Color(0xFF1C232C),
    surfaceContainerHighest = Color(0xFF212830),
    outline = Color(0xFF656C76), outlineVariant = Color(0xFF3D444D),
    inverseSurface = Color(0xFFF0F6FC), inverseOnSurface = Color(0xFF0D1117), inversePrimary = Color(0xFF0969DA),
)

private val Default = Typography()
private val Type = Typography(
    headlineSmall = Default.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
    titleLarge = Default.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Default.titleMedium.copy(fontWeight = FontWeight.SemiBold),
)

@Composable
fun DownloaderTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalAppColors provides if (dark) DarkApp else LightApp) {
        MaterialTheme(
            colorScheme = if (dark) Dark else Light,
            typography = Type,
            shapes = Shapes(
                small = RoundedCornerShape(10.dp),
                medium = RoundedCornerShape(14.dp),
                large = RoundedCornerShape(16.dp),
            ),
            content = content,
        )
    }
}
