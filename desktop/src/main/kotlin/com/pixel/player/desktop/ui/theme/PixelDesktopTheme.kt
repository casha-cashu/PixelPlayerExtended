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
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeTonalSpot
import com.pixel.player.desktop.data.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
 * Perceptually calibrated album-derived palette backed by Google Material Color Utilities HCT
 * (`SchemeTonalSpot` / `SchemeMonochrome`), mirroring Android's `FullPlayerContent` & `LyricsSheet`
 * with guaranteed WCAG contrast across every cover art hue and monochrome covers.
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

fun buildAlbumPlayerColors(
    seed: ExtractedSeed,
    themeMode: ThemeMode
): AlbumPlayerColors {
    val isDark = themeMode != ThemeMode.LIGHT
    val hct = Hct.fromInt(seed.argb)
    val scheme = if (seed.isNeutral) {
        SchemeMonochrome(sourceColorHct = hct, isDark = isDark, contrastLevel = 0.0)
    } else {
        SchemeTonalSpot(sourceColorHct = hct, isDark = isDark, contrastLevel = 0.0)
    }

    return if (!isDark) {
        AlbumPlayerColors(
            container = Color(scheme.primaryContainer),
            content = Color(scheme.onPrimaryContainer),
            accent = Color(scheme.primary),
            accentContent = Color(scheme.onPrimary),
            playPauseContainer = Color(scheme.tertiaryContainer),
            playPauseContent = Color(scheme.onTertiaryContainer),
            secondaryButtonContainer = Color(scheme.secondaryContainer),
            secondaryButtonContent = Color(scheme.onSecondaryContainer),
            controlContainer = Color.White.copy(alpha = 0.84f),
            controlContent = Color(scheme.onSurface),
            pillContainer = Color(scheme.surfaceContainerHigh).copy(alpha = 0.72f)
        )
    } else {
        val baseContainer = Color(scheme.primaryContainer)
        val container = if (themeMode == ThemeMode.AMOLED) {
            Color(
                red = baseContainer.red * 0.62f,
                green = baseContainer.green * 0.62f,
                blue = baseContainer.blue * 0.62f,
                alpha = 1f
            )
        } else {
            baseContainer
        }
        AlbumPlayerColors(
            container = container,
            content = Color(scheme.onPrimaryContainer),
            accent = Color(scheme.primary),
            accentContent = Color(scheme.onPrimary),
            playPauseContainer = Color(scheme.tertiary),
            playPauseContent = Color(scheme.onTertiary),
            secondaryButtonContainer = Color(scheme.primary),
            secondaryButtonContent = Color(scheme.onPrimary),
            controlContainer = Color(scheme.surfaceContainerLowest).copy(alpha = 0.86f),
            controlContent = Color(scheme.onSurface),
            pillContainer = Color.Black.copy(alpha = 0.24f)
        )
    }
}

@Composable
fun rememberAlbumPlayerColors(
    artPath: String?,
    dynamicEnabled: Boolean,
    themeMode: ThemeMode
): AlbumPlayerColors {
    val initialSeed = if (dynamicEnabled) {
        DynamicPaletteExtractor.getCachedSeed(artPath) ?: DynamicPaletteExtractor.DEFAULT_SEED
    } else {
        DynamicPaletteExtractor.DEFAULT_SEED
    }

    val seed by produceState(initialValue = initialSeed, artPath, dynamicEnabled) {
        value = if (!dynamicEnabled || artPath.isNullOrBlank()) {
            DynamicPaletteExtractor.DEFAULT_SEED
        } else {
            DynamicPaletteExtractor.getCachedSeed(artPath) ?: withContext(Dispatchers.IO) {
                DynamicPaletteExtractor.extractSeed(artPath)
            }
        }
    }

    val target = buildAlbumPlayerColors(seed, themeMode)
    val spec = tween<Color>(450)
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
