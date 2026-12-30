package com.pixel.player.desktop.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.sp
import java.io.File

@OptIn(ExperimentalTextApi::class)
object DesktopFonts {

    private val gflexBytes: ByteArray? by lazy {
        DesktopFonts::class.java.classLoader?.getResourceAsStream("fonts/gflex_variable.ttf")?.readBytes()
    }

    private val nunitoBytes: ByteArray? by lazy {
        DesktopFonts::class.java.classLoader?.getResourceAsStream("fonts/nunito_variable.ttf")?.readBytes()
    }

    private fun buildVarFont(
        bytes: ByteArray?,
        tag: String,
        weight: FontWeight,
        settings: FontVariation.Settings
    ): Font? {
        if (bytes == null) return null
        return runCatching {
            Font(
                identity = "${tag}_${weight.weight}_${settings.settings.joinToString("_") { "${it.axisName}${it.toVariationValue(null)}" }}",
                data = bytes,
                weight = weight,
                variationSettings = settings
            )
        }.getOrElse {
            runCatching { Font(identity = "${tag}_fb_${weight.weight}", data = bytes, weight = weight) }.getOrNull()
        }
    }

    val NunitoCyrillic: FontFamily by lazy {
        val weights = listOf(
            FontWeight.Normal,
            FontWeight.Medium,
            FontWeight.SemiBold,
            FontWeight.Bold,
            FontWeight.ExtraBold
        )
        val loaded = weights.mapNotNull { w ->
            // Match Android Type.kt +100 weight offset so Cyrillic matches Google Sans Flex optical weight
            val optical = (w.weight + 100).coerceIn(200, 1000)
            buildVarFont(
                nunitoBytes,
                "nunito",
                w,
                FontVariation.Settings(FontVariation.weight(optical))
            )
        }
        if (loaded.isNotEmpty()) FontFamily(loaded) else FontFamily.SansSerif
    }

    val GoogleSansFlex: FontFamily by lazy {
        val weights = listOf(
            FontWeight.Normal,
            FontWeight.Medium,
            FontWeight.SemiBold,
            FontWeight.Bold,
            FontWeight.ExtraBold
        )
        val loaded = weights.mapNotNull { w ->
            buildVarFont(
                gflexBytes,
                "gflex",
                w,
                FontVariation.Settings(
                    FontVariation.weight(w.weight),
                    FontVariation.Setting("ROND", 100f)
                )
            )
        }
        if (loaded.isNotEmpty()) FontFamily(loaded) else FontFamily.SansSerif
    }

    /** Expressive wide rounded display font for pure-Latin hero headlines matching alpha.40 Home. */
    val DisplayHero: FontFamily by lazy {
        val gflexHero = buildVarFont(
            gflexBytes,
            "gflex_hero",
            FontWeight.Bold,
            FontVariation.Settings(
                FontVariation.weight(760),
                FontVariation.Setting("wdth", 142f),
                FontVariation.Setting("ROND", 100f)
            )
        )
        if (gflexHero != null) FontFamily(gflexHero) else GoogleSansFlex
    }

    val NotoSansCjk: FontFamily by lazy {
        val boldFile = File("/usr/share/fonts/noto-cjk/NotoSansCJK-Bold.ttc")
        val regularFile = File("/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc")
        val loaded = buildList {
            if (regularFile.isFile) {
                runCatching { Font(file = regularFile, weight = FontWeight.Normal) }.getOrNull()?.let(::add)
                runCatching { Font(file = regularFile, weight = FontWeight.Medium) }.getOrNull()?.let(::add)
            }
            if (boldFile.isFile) {
                runCatching { Font(file = boldFile, weight = FontWeight.SemiBold) }.getOrNull()?.let(::add)
                runCatching { Font(file = boldFile, weight = FontWeight.Bold) }.getOrNull()?.let(::add)
                runCatching { Font(file = boldFile, weight = FontWeight.ExtraBold) }.getOrNull()?.let(::add)
            }
        }
        if (loaded.isNotEmpty()) FontFamily(loaded) else FontFamily.SansSerif
    }

    /**
     * `gflex_variable.ttf` contains NO Cyrillic or CJK glyphs. On Skia desktop, mixing it with
     * non-Latin scripts falls back to mismatched system fonts. Use Google Sans Flex for basic
     * Latin, Noto Sans CJK (when installed) for JP/ZH/KO, and rounded Nunito for Cyrillic!
     */
    fun String.isPureBasicLatin(): Boolean {
        for (ch in this) {
            if (ch.isLetter() && ch.code > 0x024F) return false
        }
        return true
    }

    fun String.hasCjkOrHangul(): Boolean {
        for (ch in this) {
            val block = Character.UnicodeBlock.of(ch)
            if (block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
                block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B ||
                block == Character.UnicodeBlock.HIRAGANA ||
                block == Character.UnicodeBlock.KATAKANA ||
                block == Character.UnicodeBlock.HANGUL_SYLLABLES ||
                block == Character.UnicodeBlock.HANGUL_JAMO
            ) return true
        }
        return false
    }

    fun displayFontFor(text: String): FontFamily = when {
        text.isNotEmpty() && text.isPureBasicLatin() -> DisplayHero
        text.hasCjkOrHangul() -> NotoSansCjk
        else -> NunitoCyrillic
    }

    fun lyricsFontFor(text: String): FontFamily = when {
        text.isNotEmpty() && text.isPureBasicLatin() -> GoogleSansFlex
        text.hasCjkOrHangul() -> NotoSansCjk
        else -> NunitoCyrillic
    }

    val Typography: Typography by lazy {
        val f = NunitoCyrillic
        Typography(
            displayLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.ExtraBold, fontSize = 52.sp, lineHeight = 52.sp, letterSpacing = (-0.8).sp),
            displayMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 38.sp, lineHeight = 42.sp, letterSpacing = (-0.5).sp),
            headlineLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp),
            headlineMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 30.sp),
            headlineSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 20.sp, lineHeight = 26.sp),
            titleLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp),
            titleMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
            titleSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
            bodyLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
            bodyMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
            bodySmall = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
            labelLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
            labelMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
            labelSmall = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp)
        )
    }
}
