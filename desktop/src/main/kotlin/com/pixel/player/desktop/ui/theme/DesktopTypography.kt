package com.pixel.player.desktop.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.sp

object DesktopFonts {

    private fun loadResourceFont(path: String, weight: FontWeight): Font? = runCatching {
        val bytes = DesktopFonts::class.java.classLoader?.getResourceAsStream(path)?.readBytes()
            ?: return null
        Font(identity = "${path}_${weight.weight}", data = bytes, weight = weight)
    }.getOrNull()

    val NunitoCyrillic: FontFamily by lazy {
        val loaded = listOfNotNull(
            loadResourceFont("fonts/nunito_variable.ttf", FontWeight.Normal),
            loadResourceFont("fonts/nunito_variable.ttf", FontWeight.Medium),
            loadResourceFont("fonts/nunito_variable.ttf", FontWeight.SemiBold),
            loadResourceFont("fonts/nunito_variable.ttf", FontWeight.Bold),
            loadResourceFont("fonts/nunito_variable.ttf", FontWeight.ExtraBold)
        )
        if (loaded.isNotEmpty()) FontFamily(loaded) else FontFamily.SansSerif
    }

    val GoogleSansFlex: FontFamily by lazy {
        val loaded = listOfNotNull(
            loadResourceFont("fonts/gflex_variable.ttf", FontWeight.Normal),
            loadResourceFont("fonts/gflex_variable.ttf", FontWeight.Medium),
            loadResourceFont("fonts/gflex_variable.ttf", FontWeight.SemiBold),
            loadResourceFont("fonts/gflex_variable.ttf", FontWeight.Bold),
            loadResourceFont("fonts/gflex_variable.ttf", FontWeight.ExtraBold)
        )
        if (loaded.isNotEmpty()) FontFamily(loaded) else FontFamily.SansSerif
    }

    /** Hybrid matching PixelPlayer Extended on Android: Google Sans Flex for Latin, Nunito for Cyrillic. */
    fun lyricsFontFor(text: String): FontFamily =
        if (text.any { it in '\u0400'..'\u04FF' }) NunitoCyrillic else GoogleSansFlex

    val Typography: Typography by lazy {
        val f = NunitoCyrillic
        Typography(
            displayLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 50.sp),
            displayMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp),
            headlineLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp),
            headlineMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 30.sp),
            headlineSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
            titleLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
            titleMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
            titleSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
            bodyLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
            bodyMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
            bodySmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
            labelLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
            labelMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
            labelSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp)
        )
    }
}
