package fi.jspit.networkacceptance.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import fi.jspit.networkacceptance.data.ThemeMode

private val Light = lightColorScheme(
    primary = Color(0xFF1F5E8C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE5FA),
    onPrimaryContainer = Color(0xFF001D31),
    secondary = Color(0xFF50606F),
    secondaryContainer = Color(0xFFD5E4F5),
    onSecondaryContainer = Color(0xFF0D1D29),
    background = Color(0xFFF6F8FA),
    surface = Color(0xFFF6F8FA),
    surfaceContainer = Color(0xFFEAEEF2),
    surfaceContainerHigh = Color(0xFFE4E9ED),
    surfaceContainerLow = Color(0xFFF0F3F6),
    surfaceContainerLowest = Color.White,
    surfaceContainerHighest = Color(0xFFDEE3E8),
    surfaceVariant = Color(0xFFDDE3EA),
    onSurfaceVariant = Color(0xFF41474D),
    outline = Color(0xFF71787E),
    outlineVariant = Color(0xFFC1C7CE),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF97CBF7),
    onPrimary = Color(0xFF003351),
    primaryContainer = Color(0xFF0A4A74),
    onPrimaryContainer = Color(0xFFCDE5FA),
    secondary = Color(0xFFB8C8D9),
    secondaryContainer = Color(0xFF384956),
    onSecondaryContainer = Color(0xFFD5E4F5),
    background = Color(0xFF101417),
    surface = Color(0xFF101417),
    surfaceContainer = Color(0xFF1C2024),
    surfaceContainerHigh = Color(0xFF262B2E),
    surfaceContainerLow = Color(0xFF181C20),
    surfaceContainerLowest = Color(0xFF0B0F12),
    surfaceContainerHighest = Color(0xFF313539),
    surfaceVariant = Color(0xFF41474D),
    onSurfaceVariant = Color(0xFFC1C7CE),
    outline = Color(0xFF8B9198),
    outlineVariant = Color(0xFF41474D),
)

/** Colours for the verdicts. Every verdict also has an icon and a text, so colour is never the only cue. */
@Immutable
data class StatusColors(
    val pass: Color,
    val passContainer: Color,
    val fail: Color,
    val failContainer: Color,
    val unclear: Color,
    val unclearContainer: Color,
    val neutral: Color,
    val neutralContainer: Color,
)

private val LightStatus = StatusColors(
    pass = Color(0xFF1B6B3A), passContainer = Color(0xFFD3F2DC),
    fail = Color(0xFFB3261E), failContainer = Color(0xFFFADCD9),
    unclear = Color(0xFF7A4F00), unclearContainer = Color(0xFFFFE9C2),
    neutral = Color(0xFF565B60), neutralContainer = Color(0xFFE1E5E9),
)

private val DarkStatus = StatusColors(
    pass = Color(0xFF8BD8A2), passContainer = Color(0xFF173A24),
    fail = Color(0xFFFFB4AB), failContainer = Color(0xFF5A1A15),
    unclear = Color(0xFFFFCF7A), unclearContainer = Color(0xFF46320A),
    neutral = Color(0xFFC3C8CC), neutralContainer = Color(0xFF2D3236),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

@Composable
fun AppTheme(mode: ThemeMode = ThemeMode.SYSTEM, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    CompositionLocalProvider(LocalStatusColors provides if (dark) DarkStatus else LightStatus) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
    }
}
