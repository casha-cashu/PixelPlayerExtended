package com.pixel.player.desktop.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.pixel.player.desktop.data.ThemeMode

private fun hsl(h: Float, s: Float, l: Float): Color {
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val x = c * (1f - kotlin.math.abs(((h / 60f) % 2f) - 1f))
    val m = l - c / 2f
    val (r, g, b) = when {
        h < 60f -> Triple(c, x, 0f)
        h < 120f -> Triple(x, c, 0f)
        h < 180f -> Triple(0f, c, x)
        h < 240f -> Triple(0f, x, c)
        h < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Color((r + m).coerceIn(0f, 1f), (g + m).coerceIn(0f, 1f), (b + m).coerceIn(0f, 1f))
}

private fun colorToHue(color: Color): Float {
    val hsb = java.awt.Color.RGBtoHSB(
        (color.red * 255).toInt(),
        (color.green * 255).toInt(),
        (color.blue * 255).toInt(),
        null
    )
    return hsb[0] * 360f
}

/** Exact Android PixelPlayer Extended default dark palette (from Color.kt). */
private val MobileDarkColorScheme = darkColorScheme(
    primary = Color(0xFFC8BFFF),
    onPrimary = Color(0xFF30285F),
    primaryContainer = Color(0xFF473F77),
    onPrimaryContainer = Color(0xFFE5DEFF),
    inversePrimary = Color(0xFF5F5791),
    secondary = Color(0xFFC9C3DC),
    onSecondary = Color(0xFF312E41),
    secondaryContainer = Color(0xFF484459),
    onSecondaryContainer = Color(0xFFE5DFF9),
    tertiary = Color(0xFFECB8CD),
    onTertiary = Color(0xFF482536),
    tertiaryContainer = Color(0xFF613B4C),
    onTertiaryContainer = Color(0xFFFFD8E7),
    background = Color(0xFF141318),
    onBackground = Color(0xFFE5E1E9),
    surface = Color(0xFF141318),
    onSurface = Color(0xFFE5E1E9),
    surfaceVariant = Color(0xFF48454E),
    onSurfaceVariant = Color(0xFFC9C5D0),
    surfaceTint = Color(0xFFC8BFFF),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF938F99),
    outlineVariant = Color(0xFF48454E),
    surfaceContainerLowest = Color(0xFF0E0D13),
    surfaceContainerLow = Color(0xFF1C1B20),
    surfaceContainer = Color(0xFF201F25),
    surfaceContainerHigh = Color(0xFF2B292F),
    surfaceContainerHighest = Color(0xFF35343A)
)

private val MobileAmoledColorScheme = MobileDarkColorScheme.copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0C0B0F),
    surfaceContainer = Color(0xFF141318),
    surfaceContainerHigh = Color(0xFF1C1B20),
    surfaceContainerHighest = Color(0xFF25242A)
)

/** Exact Android PixelPlayer Extended default light palette (from Color.kt). */
private val MobileLightColorScheme = lightColorScheme(
    primary = Color(0xFF5F5791),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE5DEFF),
    onPrimaryContainer = Color(0xFF473F77),
    secondary = Color(0xFF5F5C71),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE5DFF9),
    onSecondaryContainer = Color(0xFF484459),
    tertiary = Color(0xFF7C5264),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFD8E7),
    onTertiaryContainer = Color(0xFF613B4C),
    background = Color(0xFFFDF8FF),
    onBackground = Color(0xFF1C1B20),
    surface = Color(0xFFFDF8FF),
    onSurface = Color(0xFF1C1B20),
    surfaceVariant = Color(0xFFE5E0EC),
    onSurfaceVariant = Color(0xFF48454E),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF7F2FA),
    surfaceContainer = Color(0xFFF1ECF4),
    surfaceContainerHigh = Color(0xFFEBE6EE),
    surfaceContainerHighest = Color(0xFFE5E1E9),
    outline = Color(0xFF79767F),
    outlineVariant = Color(0xFFC9C5D0),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF)
)

/**
 * Rich, saturated album-derived palette mirroring Android's `FullPlayerContent` & `LyricsSheet`
 * (deep olive/indigo/plum card surface with high-contrast pastel play/pause & highlight accents).
 */
@Immutable
data class AlbumPlayerColors(
    val container: Color,
    val content: Color,
    val accent: Color,
    val accentContent: Color,
    val playPauseContainer: Color,
    val playPauseContent: Color,
    val secondaryButtonContainer: Color,
    val secondaryButtonContent: Color,
    val controlContainer: Color,
    val controlContent: Color,
    val pillContainer: Color
)

@Composable
fun rememberAlbumPlayerColors(
    artPath: String?,
    dynamicEnabled: Boolean,
    themeMode: ThemeMode
): AlbumPlayerColors {
    val seed = remember(artPath, dynamicEnabled) {
        if (dynamicEnabled) DynamicPaletteExtractor.extractSeedColor(artPath) else Color(0xFF6C4FF5)
    }
    val h = colorToHue(seed)
    val hPrevNext = (h + 12f) % 360f
    val hPlayPause = (h + 118f) % 360f

    val target = if (themeMode == ThemeMode.LIGHT) {
        AlbumPlayerColors(
            container = hsl(h, 0.45f, 0.89f),
            content = hsl(h, 0.55f, 0.14f),
            accent = hsl(h, 0.58f, 0.32f),
            accentContent = Color.White,
            playPauseContainer = hsl(hPlayPause, 0.44f, 0.78f),
            playPauseContent = hsl(hPlayPause, 0.55f, 0.14f),
            secondaryButtonContainer = hsl(hPrevNext, 0.48f, 0.80f),
            secondaryButtonContent = hsl(hPrevNext, 0.55f, 0.15f),
            controlContainer = Color.White.copy(alpha = 0.72f),
            controlContent = hsl(h, 0.40f, 0.16f),
            pillContainer = hsl(h, 0.38f, 0.82f)
        )
    } else {
        // Rich dark tonal surface like mobile olive/indigo FullPlayerContent & LyricsSheet
        AlbumPlayerColors(
            container = hsl(h, 0.62f, 0.17f),
            content = hsl(h, 0.50f, 0.90f),
            accent = hsl(h, 0.72f, 0.78f),
            accentContent = hsl(h, 0.65f, 0.14f),
            playPauseContainer = hsl(hPlayPause, 0.48f, 0.78f),
            playPauseContent = hsl(hPlayPause, 0.55f, 0.13f),
            secondaryButtonContainer = hsl(hPrevNext, 0.58f, 0.74f),
            secondaryButtonContent = hsl(hPrevNext, 0.60f, 0.13f),
            controlContainer = Color(0xFF0E0D13).copy(alpha = 0.82f),
            controlContent = Color(0xFFF4EFF7),
            pillContainer = Color.Black.copy(alpha = 0.28f)
        )
    }

    val spec = tween<Color>(500)
    return AlbumPlayerColors(
        container = animateColorAsState(target.container, spec).value,
        content = animateColorAsState(target.content, spec).value,
        accent = animateColorAsState(target.accent, spec).value,
        accentContent = animateColorAsState(target.accentContent, spec).value,
        playPauseContainer = animateColorAsState(target.playPauseContainer, spec).value,
        playPauseContent = animateColorAsState(target.playPauseContent, spec).value,
        secondaryButtonContainer = animateColorAsState(target.secondaryButtonContainer, spec).value,
        secondaryButtonContent = animateColorAsState(target.secondaryButtonContent, spec).value,
        controlContainer = animateColorAsState(target.controlContainer, spec).value,
        controlContent = animateColorAsState(target.controlContent, spec).value,
        pillContainer = animateColorAsState(target.pillContainer, spec).value
    )
}

fun buildTonalColorScheme(themeMode: ThemeMode): ColorScheme = when (themeMode) {
    ThemeMode.LIGHT -> MobileLightColorScheme
    ThemeMode.AMOLED -> MobileAmoledColorScheme
    ThemeMode.DARK -> MobileDarkColorScheme
}

@Composable
fun PixelDesktopTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val target = buildTonalColorScheme(themeMode)
    MaterialTheme(
        colorScheme = target,
        typography = DesktopFonts.Typography,
        content = content
    )
}
