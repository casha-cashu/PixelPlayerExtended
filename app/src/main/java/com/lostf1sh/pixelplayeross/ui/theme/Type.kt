package com.lostf1sh.pixelplayeross.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import android.graphics.fonts.FontStyle as PlatformFontStyle
import androidx.annotation.FontRes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.lostf1sh.pixelplayeross.R
import java.util.concurrent.ConcurrentHashMap

private const val CyrillicNunitoWeightOffset = 100

private object HybridTypefaceLoader : AndroidFont.TypefaceLoader {
    private val cache = ConcurrentHashMap<String, Typeface>()

    override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
        if (font !is HybridFallbackFont) return null
        return cache.getOrPut(font.cacheKey) {
            val resources = context.resources
            val slantStyle = if (font.style == FontStyle.Italic) {
                PlatformFontStyle.FONT_SLANT_ITALIC
            } else {
                PlatformFontStyle.FONT_SLANT_UPRIGHT
            }
            val primary = PlatformFont.Builder(resources, font.primaryResId)
                .setWeight(font.weight.weight)
                .setSlant(slantStyle)
                .setFontVariationSettings(font.primaryAxes)
                .build()
            val fallbackWeight = (font.weight.weight + font.fallbackWeightOffset).coerceIn(200, 1000)
            val fallback = PlatformFont.Builder(resources, font.fallbackResId)
                .setWeight(fallbackWeight)
                .setSlant(slantStyle)
                .setFontVariationSettings("'wght' $fallbackWeight")
                .build()
            Typeface.CustomFallbackBuilder(PlatformFontFamily.Builder(primary).build())
                .addCustomFallback(PlatformFontFamily.Builder(fallback).build())
                .setStyle(PlatformFontStyle(font.weight.weight, slantStyle))
                .setSystemFallback("sans-serif")
                .build()
        }
    }

    override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? =
        loadBlocking(context, font)
}

@OptIn(ExperimentalTextApi::class)
private class HybridFallbackFont(
    @FontRes val primaryResId: Int,
    @FontRes val fallbackResId: Int,
    override val weight: FontWeight,
    val primaryAxes: String,
    val fallbackWeightOffset: Int = CyrillicNunitoWeightOffset,
    override val style: FontStyle = FontStyle.Normal
) : AndroidFont(
    loadingStrategy = FontLoadingStrategy.Blocking,
    typefaceLoader = HybridTypefaceLoader,
    variationSettings = FontVariation.Settings()
) {
    val cacheKey: String = "$primaryResId|$fallbackResId|${weight.weight}|$primaryAxes|$fallbackWeightOffset|${style.value}"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HybridFallbackFont) return false
        return cacheKey == other.cacheKey
    }

    override fun hashCode(): Int = cacheKey.hashCode()
}

private fun hybridFlexFont(weight: FontWeight, rond: Float? = null): HybridFallbackFont {
    val axes = if (rond != null) "'wght' ${weight.weight}, 'ROND' $rond" else "'wght' ${weight.weight}"
    return HybridFallbackFont(
        primaryResId = R.font.gflex_variable,
        fallbackResId = R.font.nunito_variable,
        weight = weight,
        primaryAxes = axes
    )
}

/**
 * Builds a hybrid display [FontFamily] using Google Sans Flex for Latin/punctuation with
 * variable axes and Nunito (rounded) as the Cyrillic fallback, plus system sans-serif for CJK.
 * Width and slant are rounded to integers so animated axes don't grow the typeface cache unboundedly.
 */
fun hybridFlexDisplayFontFamily(
    weight: Int,
    width: Float? = null,
    slant: Float? = null,
    rond: Float? = null,
    grade: Int? = null,
    xtra: Float? = null,
    yopq: Float? = null,
    ytlc: Float? = null,
    fallbackWeightOffset: Int = CyrillicNunitoWeightOffset
): FontFamily {
    val clampedWeight = weight.coerceIn(100, 1000)
    val axes = buildList {
        add("'wght' $clampedWeight")
        width?.let { add("'wdth' ${it.coerceIn(25f, 151f).toInt()}") }
        slant?.let { add("'slnt' ${it.coerceIn(-10f, 0f).toInt()}") }
        rond?.let { add("'ROND' ${it.coerceIn(0f, 100f).toInt()}") }
        grade?.let { add("'GRAD' ${it.coerceIn(0, 100)}") }
        xtra?.let { add("'XTRA' ${it.toInt()}") }
        yopq?.let { add("'YOPQ' ${it.toInt()}") }
        ytlc?.let { add("'YTLC' ${it.toInt()}") }
    }.joinToString(", ")
    return FontFamily(
        HybridFallbackFont(
            primaryResId = R.font.gflex_variable,
            fallbackResId = R.font.nunito_variable,
            weight = FontWeight(clampedWeight),
            primaryAxes = axes,
            fallbackWeightOffset = fallbackWeightOffset
        )
    )
}

val MontserratFamily = FontFamily(
    hybridFlexFont(FontWeight.Black),
    hybridFlexFont(FontWeight.ExtraBold),
    hybridFlexFont(FontWeight.Bold),
    hybridFlexFont(FontWeight.SemiBold),
    hybridFlexFont(FontWeight.Medium),
    hybridFlexFont(FontWeight.Normal),
    hybridFlexFont(FontWeight.Light),
)

val ExpTitleTypography: Typography
    @Composable @ReadOnlyComposable
    get() = if (LocalUseSystemFont.current) SystemExpTitleTypography else BundledExpTitleTypography

private val BundledExpTitleTypography = expressTitleTypography(MontserratFamily)
private val SystemExpTitleTypography = expressTitleTypography(FontFamily.Default)

private fun expressTitleTypography(fontFamily: FontFamily) = Typography(
    displayLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 60.sp,
        textGeometricTransform = TextGeometricTransform(scaleX = 1.5f),
        letterSpacing = (-0.02).em,
        lineHeight = 0.95.em,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    ),
    displayMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 50.sp,
        letterSpacing = (-0.02).em,
        lineHeight = 0.95.em,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    ),
    titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        textGeometricTransform = TextGeometricTransform(scaleX = 1.3f),
        letterSpacing = (-0.02).em,
        lineHeight = 0.95.em,
        platformStyle = PlatformTextStyle(includeFontPadding = false)
    )
)

private const val RoundedSansFlexRond = 100f

val RoundedSans: FontFamily
    @Composable @ReadOnlyComposable
    get() = if (LocalUseSystemFont.current) FontFamily.Default else BundledRoundedSans

@Composable
internal fun rememberDisplayFont(vararg keys: Any, bundledFont: () -> FontFamily): FontFamily =
    if (LocalUseSystemFont.current) FontFamily.Default else remember(*keys, calculation = bundledFont)

@Composable
internal fun TextStyle.withInterfaceFont(): TextStyle =
    if (LocalUseSystemFont.current) remember(this) { copy(fontFamily = FontFamily.Default) } else this

private val BundledRoundedSans = FontFamily(
    hybridFlexFont(FontWeight.Light, rond = RoundedSansFlexRond),
    hybridFlexFont(FontWeight.Normal, rond = RoundedSansFlexRond),
    hybridFlexFont(FontWeight.Medium, rond = RoundedSansFlexRond),
    hybridFlexFont(FontWeight.SemiBold, rond = RoundedSansFlexRond),
    hybridFlexFont(FontWeight.Bold, rond = RoundedSansFlexRond),
    hybridFlexFont(FontWeight.ExtraBold, rond = RoundedSansFlexRond),
)

val Typography = appTypography(BundledRoundedSans)
internal val SystemTypography = appTypography(FontFamily.Default)

private fun appTypography(fontFamily: FontFamily) = Typography(
    displayLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 56.sp,
        letterSpacing = 0.sp
    ),
    displayMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 36.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.4.sp
    ),
    labelLarge = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = fontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.5.sp
    )
)
