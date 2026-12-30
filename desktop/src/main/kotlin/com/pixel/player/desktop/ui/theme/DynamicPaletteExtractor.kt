package com.pixel.player.desktop.ui.theme

import androidx.compose.ui.graphics.Color
import java.awt.Image
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

object DynamicPaletteExtractor {

    private val DEFAULT_SEED = Color(0xFF6750A4)
    private val cache = object : LinkedHashMap<String, Color>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Color>?): Boolean = size > 128
    }

    fun extractSeedColor(artPath: String?): Color {
        if (artPath.isNullOrBlank()) return DEFAULT_SEED
        synchronized(cache) { cache[artPath]?.let { return it } }

        val seed = runCatching {
            val file = File(artPath)
            if (!file.isFile) return@runCatching DEFAULT_SEED
            val img = ImageIO.read(file) ?: return@runCatching DEFAULT_SEED
            val scaled = BufferedImage(24, 24, BufferedImage.TYPE_INT_RGB)
            val g = scaled.createGraphics()
            g.drawImage(img.getScaledInstance(24, 24, Image.SCALE_SMOOTH), 0, 0, null)
            g.dispose()

            var bestHue = -1f
            var bestScore = -1f
            val hueBuckets = FloatArray(24)
            val hueSumSat = FloatArray(24)
            val hueSumVal = FloatArray(24)
            val hueCount = IntArray(24)
            val hsb = FloatArray(3)

            for (y in 0 until 24) {
                for (x in 0 until 24) {
                    val rgb = scaled.getRGB(x, y)
                    val r = (rgb shr 16) and 0xFF
                    val gr = (rgb shr 8) and 0xFF
                    val b = rgb and 0xFF
                    java.awt.Color.RGBtoHSB(r, gr, b, hsb)
                    val sat = hsb[1]
                    val bri = hsb[2]
                    if (bri < 0.14f || bri > 0.94f || sat < 0.12f) continue
                    val bucket = ((hsb[0] * 24f).toInt()).coerceIn(0, 23)
                    val weight = sat * sat * (0.4f + bri)
                    hueBuckets[bucket] += weight
                    hueSumSat[bucket] += sat
                    hueSumVal[bucket] += bri
                    hueCount[bucket]++
                }
            }

            var bestIdx = -1
            for (i in 0 until 24) {
                if (hueBuckets[i] > bestScore) {
                    bestScore = hueBuckets[i]
                    bestIdx = i
                }
            }

            if (bestIdx >= 0 && hueCount[bestIdx] > 0) {
                bestHue = (bestIdx + 0.5f) / 24f
                val avgSat = (hueSumSat[bestIdx] / hueCount[bestIdx]).coerceIn(0.45f, 0.85f)
                val avgBri = (hueSumVal[bestIdx] / hueCount[bestIdx]).coerceIn(0.55f, 0.90f)
                val awt = java.awt.Color.getHSBColor(bestHue, avgSat, avgBri)
                Color(awt.red, awt.green, awt.blue)
            } else {
                DEFAULT_SEED
            }
        }.getOrDefault(DEFAULT_SEED)

        synchronized(cache) { cache[artPath] = seed }
        return seed
    }
}
