package im.veasna.lite.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The desktop app's tokens (veasna-desktop styles.css). Text pairs meet WCAG 2.2 AA. */
@Immutable
data class Tokens(
    val bubbleOut: Color,
    val bubbleIn: Color,
    val text2: Color,
    val ok: Color,
    val danger: Color,
    val gold: Color,
)

private val LightTokens = Tokens(
    bubbleOut = Color(0xFFDFE8FF),
    bubbleIn = Color(0xFFF1F3F7),
    text2 = Color(0xFF4A5468),
    ok = Color(0xFF157347),
    danger = Color(0xFFB42318),
    gold = Color(0xFF8A6100),
)

private val DarkTokens = Tokens(
    bubbleOut = Color(0xFF23345F),
    bubbleIn = Color(0xFF222A38),
    text2 = Color(0xFFB3BCCC),
    ok = Color(0xFF6FD39A),
    danger = Color(0xFFFF8A80),
    gold = Color(0xFFF2C14E),
)

val LocalTokens = staticCompositionLocalOf { LightTokens }

private val Light = lightColorScheme(
    primary = Color(0xFF1D47C4),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFE8FF),
    onPrimaryContainer = Color(0xFF121826),
    background = Color.White,
    onBackground = Color(0xFF121826),
    surface = Color.White,
    onSurface = Color(0xFF121826),
    surfaceVariant = Color(0xFFF4F6FA),
    onSurfaceVariant = Color(0xFF4A5468),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF4F6FA),
    surfaceContainer = Color(0xFFF4F6FA),
    surfaceContainerHigh = Color(0xFFE9EDF5),
    surfaceContainerHighest = Color(0xFFE9EDF5),
    secondaryContainer = Color(0xFFDFE8FF),
    onSecondaryContainer = Color(0xFF121826),
    outline = Color(0xFF6B7488),
    outlineVariant = Color(0xFFC9D0DC),
    error = Color(0xFFB42318),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF8AA5FF),
    onPrimary = Color(0xFF0B1020),
    primaryContainer = Color(0xFF23345F),
    onPrimaryContainer = Color(0xFFEEF1F7),
    background = Color(0xFF10141C),
    onBackground = Color(0xFFEEF1F7),
    surface = Color(0xFF10141C),
    onSurface = Color(0xFFEEF1F7),
    surfaceVariant = Color(0xFF171C26),
    onSurfaceVariant = Color(0xFFB3BCCC),
    surfaceContainerLowest = Color(0xFF0B0F16),
    surfaceContainerLow = Color(0xFF171C26),
    surfaceContainer = Color(0xFF171C26),
    surfaceContainerHigh = Color(0xFF212838),
    surfaceContainerHighest = Color(0xFF212838),
    secondaryContainer = Color(0xFF23345F),
    onSecondaryContainer = Color(0xFFEEF1F7),
    outline = Color(0xFF8792A8),
    outlineVariant = Color(0xFF3A4356),
    error = Color(0xFFFF8A80),
)

@Composable
fun VeasnaTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    androidx.compose.runtime.CompositionLocalProvider(LocalTokens provides if (dark) DarkTokens else LightTokens) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
