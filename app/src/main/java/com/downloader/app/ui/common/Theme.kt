package com.downloader.app.ui.common

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.downloader.app.core.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF1746D1), onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE5FF), onPrimaryContainer = Color(0xFF0A2478),
    secondary = Color(0xFF4D5866), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDE5FF), onSecondaryContainer = Color(0xFF0A2478),
    tertiary = Color(0xFF0B7A55), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFC9F2DF), onTertiaryContainer = Color(0xFF003824),
    error = Color(0xFFB3261E), onError = Color.White,
    errorContainer = Color(0xFFFCE0DD), onErrorContainer = Color(0xFF5F120D),
    background = Color(0xFFF6F7F9), onBackground = Color(0xFF14181E),
    surface = Color(0xFFF6F7F9), onSurface = Color(0xFF14181E),
    surfaceVariant = Color(0xFFE6E9EE), onSurfaceVariant = Color(0xFF4A5462),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color.White,
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFECEFF3),
    surfaceContainerHighest = Color(0xFFE3E7EC),
    outline = Color(0xFF76808E), outlineVariant = Color(0xFFD5DAE1),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9BDFF), onPrimary = Color(0xFF05206F),
    primaryContainer = Color(0xFF1F3C9A), onPrimaryContainer = Color(0xFFDDE5FF),
    secondary = Color(0xFFBCC6D3), onSecondary = Color(0xFF26303C),
    secondaryContainer = Color(0xFF26386F), onSecondaryContainer = Color(0xFFDDE5FF),
    tertiary = Color(0xFF7FDBB4), onTertiary = Color(0xFF003824),
    tertiaryContainer = Color(0xFF00513A), onTertiaryContainer = Color(0xFFC9F2DF),
    error = Color(0xFFFFB4AB), onError = Color(0xFF5F120D),
    errorContainer = Color(0xFF7D1D17), onErrorContainer = Color(0xFFFCE0DD),
    background = Color(0xFF101317), onBackground = Color(0xFFE4E7EC),
    surface = Color(0xFF101317), onSurface = Color(0xFFE4E7EC),
    surfaceVariant = Color(0xFF2C323A), onSurfaceVariant = Color(0xFFB7C0CC),
    surfaceContainerLowest = Color(0xFF0B0D10), surfaceContainerLow = Color(0xFF181C21),
    surfaceContainer = Color(0xFF1A1F25), surfaceContainerHigh = Color(0xFF242A31),
    surfaceContainerHighest = Color(0xFF2E353D),
    outline = Color(0xFF88929F), outlineVariant = Color(0xFF38404A),
)

private val Default = Typography()
private val Type = Typography(
    headlineSmall = Default.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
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
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = Type,
        shapes = Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(12.dp),
            large = RoundedCornerShape(16.dp),
        ),
        content = content,
    )
}
