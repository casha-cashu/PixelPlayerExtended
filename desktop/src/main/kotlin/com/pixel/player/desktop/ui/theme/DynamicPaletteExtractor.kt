package com.pixel.player.desktop.ui.theme

import androidx.compose.ui.graphics.Color
import com.materialkolor.hct.Hct
import com.materialkolor.quantize.QuantizerCelebi
import com.materialkolor.score.Score
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.abs

data class ExtractedSeed(
    val argb: Int,
    val isNeutral: Boolean
)

/**
 * Extracts perceptual album seed colors using real Google Material Color Utilities
 * (`QuantizerCelebi` + `Score` + `Hct`), mirroring Android's `ColorRoles.kt` including
 * grayscale/neutral artwork detection so B&W covers render crisp monochrome tones.
 */
object DynamicPaletteExtractor {

    const val DEFAULT_SEED_ARGB: Int = 0xFF6750A4.toInt()
    val DEFAULT_SEED = ExtractedSeed(argb = DEFAULT_SEED_ARGB, isNeutral = false)

    private const val NEUTRAL_PIXEL_CHROMA_THRESHOLD = 8.0
    private const val HIGH_CHROMA_THRESHOLD = 18.0
    private const val REQUIRED_NEUTRAL_POPULATION = 0.92
    private const val MAX_HIGH_CHROMA_POPULATION = 0.03
    private const val MAX_WEIGHTED_CHROMA_FOR_NEUTRAL = 9.0
    private const val GRAYSCALE_CHROMA_THRESHOLD = 12.0
    private const val MAX_GRAYSCALE_CHANNEL_DELTA = 10

    private val cache = object : LinkedHashMap<String, ExtractedSeed>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ExtractedSeed>?): Boolean = size > 160
    }

    fun getCachedSeed(artPath: String?): ExtractedSeed? {
        if (artPath.isNullOrBlank()) return DEFAULT_SEED
        return synchronized(cache) { cache[artPath] }
    }

    fun extractSeed(artPath: String?): ExtractedSeed {
        if (artPath.isNullOrBlank()) return DEFAULT_SEED
        synchronized(cache) { cache[artPath]?.let { return it } }

        val seed = runCatching {
            val file = File(artPath)
            if (!file.isFile) return@runCatching DEFAULT_SEED
            val img = ImageIO.read(file) ?: return@runCatching DEFAULT_SEED
            extractSeedFromImage(img)
        }.getOrDefault(DEFAULT_SEED)

        synchronized(cache) { cache[artPath] = seed }
        return seed
    }

    fun extractSeedColor(artPath: String?): Color = Color(extractSeed(artPath).argb)

    internal fun extractSeedFromImage(img: BufferedImage): ExtractedSeed {
        val maxDim = 96
        val ratio = minOf(
            1f,
            maxDim.toFloat() / img.width.coerceAtLeast(1),
            maxDim.toFloat() / img.height.coerceAtLeast(1)
        )
        val w = (img.width * ratio).toInt().coerceAtLeast(1)
        val h = (img.height * ratio).toInt().coerceAtLeast(1)
        val scaled = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        val g = scaled.createGraphics()
        g.drawImage(img.getScaledInstance(w, h, Image.SCALE_SMOOTH), 0, 0, null)
        g.dispose()

        val pixels = IntArray(w * h)
        scaled.getRGB(0, 0, w, h, pixels, 0, w)

        val quantized = QuantizerCelebi.quantize(pixels, 128)
        if (quantized.isEmpty()) return DEFAULT_SEED

        val neutral = isMostlyNeutralArtwork(quantized)
        if (neutral) {
            return ExtractedSeed(argb = averageColorArgb(pixels), isNeutral = true)
        }

        val scored = Score.score(
            colorsToPopulation = quantized,
            desired = 1,
            fallbackColorArgb = DEFAULT_SEED_ARGB,
            filter = true
        )
        val chosenArgb = scored.firstOrNull() ?: DEFAULT_SEED_ARGB
        val chosenHct = Hct.fromInt(chosenArgb)
        val forceNeutral = chosenHct.chroma <= GRAYSCALE_CHROMA_THRESHOLD && isArgbNearGrayscale(chosenArgb)
        return ExtractedSeed(argb = chosenArgb, isNeutral = forceNeutral)
    }

    private fun isMostlyNeutralArtwork(quantized: Map<Int, Int>): Boolean {
        var totalPop = 0.0
        var neutralPop = 0.0
        var highChromaPop = 0.0
        var weightedChroma = 0.0

        for ((argb, pop) in quantized) {
            if (pop <= 0) continue
            val r = (argb ushr 16) and 0xFF
            val g = (argb ushr 8) and 0xFF
            val b = argb and 0xFF
            if (r + g + b < 36) continue
            val chroma = Hct.fromInt(argb).chroma
            val p = pop.toDouble()
            totalPop += p
            weightedChroma += chroma * p
            if (chroma <= NEUTRAL_PIXEL_CHROMA_THRESHOLD && isArgbNearGrayscale(argb)) {
                neutralPop += p
            }
            if (chroma >= HIGH_CHROMA_THRESHOLD) {
                highChromaPop += p
            }
        }
        if (totalPop <= 0.0) return false
        return (neutralPop / totalPop) >= REQUIRED_NEUTRAL_POPULATION &&
            (highChromaPop / totalPop) <= MAX_HIGH_CHROMA_POPULATION &&
            (weightedChroma / totalPop) <= MAX_WEIGHTED_CHROMA_FOR_NEUTRAL
    }

    private fun isArgbNearGrayscale(argb: Int): Boolean {
        val r = (argb ushr 16) and 0xFF
        val g = (argb ushr 8) and 0xFF
        val b = argb and 0xFF
        return maxOf(abs(r - g), abs(g - b), abs(r - b)) <= MAX_GRAYSCALE_CHANNEL_DELTA
    }

    private fun averageColorArgb(pixels: IntArray): Int {
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L
        for (argb in pixels) {
            val a = (argb ushr 24) and 0xFF
            if (a < 28) continue
            rSum += (argb ushr 16) and 0xFF
            gSum += (argb ushr 8) and 0xFF
            bSum += argb and 0xFF
            count++
        }
        if (count == 0L) return DEFAULT_SEED_ARGB
        val r = (rSum / count).toInt().coerceIn(0, 255)
        val g = (gSum / count).toInt().coerceIn(0, 255)
        val b = (bSum / count).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
}
