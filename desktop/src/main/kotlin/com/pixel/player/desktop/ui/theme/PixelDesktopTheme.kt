package com.pixel.player.desktop.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

fun buildTonalColorScheme(seed: Color, mode: ThemeMode): ColorScheme {
    val h = colorToHue(seed)
    val h2 = (h + 25f) % 360f
    val h3 = (h + 55f) % 360f
    return when (mode) {
        ThemeMode.LIGHT -> lightColorScheme(
            primary = hsl(h, 0.56f, 0.36f),
            onPrimary = Color.White,
            primaryContainer = hsl(h, 0.72f, 0.90f),
            onPrimaryContainer = hsl(h, 0.65f, 0.14f),
            secondary = hsl(h2, 0.32f, 0.38f),
            onSecondary = Color.White,
            secondaryContainer = hsl(h2, 0.40f, 0.90f),
            onSecondaryContainer = hsl(h2, 0.45f, 0.15f),
            tertiary = hsl(h3, 0.45f, 0.40f),
            onTertiary = Color.White,
            background = hsl(h, 0.18f, 0.97f),
            onBackground = hsl(h, 0.15f, 0.10f),
            surface = hsl(h, 0.18f, 0.97f),
            onSurface = hsl(h, 0.15f, 0.10f),
            surfaceVariant = hsl(h, 0.18f, 0.90f),
            onSurfaceVariant = hsl(h, 0.14f, 0.32f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = hsl(h, 0.22f, 0.95f),
            surfaceContainer = hsl(h, 0.20f, 0.93f),
            surfaceContainerHigh = hsl(h, 0.20f, 0.90f),
            surfaceContainerHighest = hsl(h, 0.18f, 0.87f),
            outline = hsl(h, 0.12f, 0.50f),
            outlineVariant = hsl(h, 0.15f, 0.80f),
            error = Color(0xFFB3261E),
            onError = Color.White
        )
        ThemeMode.DARK, ThemeMode.AMOLED -> {
            val isAmoled = mode == ThemeMode.AMOLED
            darkColorScheme(
                primary = hsl(h, 0.72f, 0.78f),
                onPrimary = hsl(h, 0.65f, 0.16f),
                primaryContainer = hsl(h, 0.46f, 0.24f),
                onPrimaryContainer = hsl(h, 0.80f, 0.90f),
                secondary = hsl(h2, 0.38f, 0.78f),
                onSecondary = hsl(h2, 0.40f, 0.18f),
                secondaryContainer = hsl(h2, 0.26f, 0.24f),
                onSecondaryContainer = hsl(h2, 0.45f, 0.90f),
                tertiary = hsl(h3, 0.55f, 0.78f),
                onTertiary = hsl(h3, 0.50f, 0.16f),
                background = if (isAmoled) Color.Black else hsl(h, 0.18f, 0.08f),
                onBackground = hsl(h, 0.16f, 0.92f),
                surface = if (isAmoled) Color.Black else hsl(h, 0.18f, 0.08f),
                onSurface = hsl(h, 0.16f, 0.92f),
                surfaceVariant = hsl(h, 0.14f, 0.24f),
                onSurfaceVariant = hsl(h, 0.16f, 0.76f),
                surfaceContainerLowest = if (isAmoled) Color.Black else hsl(h, 0.18f, 0.06f),
                surfaceContainerLow = if (isAmoled) Color(0xFF0A0A0C) else hsl(h, 0.18f, 0.11f),
                surfaceContainer = if (isAmoled) Color(0xFF111114) else hsl(h, 0.18f, 0.13f),
                surfaceContainerHigh = if (isAmoled) Color(0xFF18181C) else hsl(h, 0.18f, 0.17f),
                surfaceContainerHighest = if (isAmoled) Color(0xFF222227) else hsl(h, 0.18f, 0.21f),
                outline = hsl(h, 0.12f, 0.56f),
                outlineVariant = hsl(h, 0.14f, 0.26f),
                error = Color(0xFFF2B8B5),
                onError = Color(0xFF601410)
            )
        }
    }
}

@Composable
fun PixelDesktopTheme(
    seedColor: Color,
    themeMode: ThemeMode,
    content: @Composable () -> Unit
) {
    val target = buildTonalColorScheme(seedColor, themeMode)
    val spec = tween<Color>(450)
    val primary by animateColorAsState(target.primary, spec)
    val primaryContainer by animateColorAsState(target.primaryContainer, spec)
    val onPrimaryContainer by animateColorAsState(target.onPrimaryContainer, spec)
    val background by animateColorAsState(target.background, spec)
    val surface by animateColorAsState(target.surface, spec)
    val surfaceContainerLow by animateColorAsState(target.surfaceContainerLow, spec)
    val surfaceContainer by animateColorAsState(target.surfaceContainer, spec)
    val surfaceContainerHigh by animateColorAsState(target.surfaceContainerHigh, spec)
    val surfaceContainerHighest by animateColorAsState(target.surfaceContainerHighest, spec)

    val animated = target.copy(
        primary = primary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        background = background,
        surface = surface,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest
    )

    MaterialTheme(
        colorScheme = animated,
        typography = DesktopFonts.Typography,
        content = content
    )
}
