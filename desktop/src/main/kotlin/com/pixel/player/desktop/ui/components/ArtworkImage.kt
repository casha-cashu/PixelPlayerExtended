package com.pixel.player.desktop.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pixel.player.desktop.data.DesktopPaths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface as SkiaSurface
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.jetbrains.skia.Image as SkiaImage

@OptIn(ExperimentalCoroutinesApi::class)
object ArtworkBitmapCache {
    private val decodeDispatcher = Dispatchers.IO.limitedParallelism(3)
    private val thumbsDir: File by lazy {
        File(DesktopPaths.artCacheDir, "thumbs").apply { mkdirs() }
    }

    private val cache = object : LinkedHashMap<String, ImageBitmap>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 260
    }

    fun get(key: String): ImageBitmap? = synchronized(cache) { cache[key] }

    fun put(key: String, bitmap: ImageBitmap) {
        synchronized(cache) { cache[key] = bitmap }
    }

    fun preload(artPath: String, decodeSizePx: Int): ImageBitmap? {
        val cacheKey = "$artPath@$decodeSizePx"
        get(cacheKey)?.let { return it }
        val loaded = decodeScaled(artPath, decodeSizePx) ?: return null
        put(cacheKey, loaded)
        return loaded
    }

    suspend fun preloadThumbnails(artPaths: List<String>, decodeSizePx: Int = 96) {
        withContext(decodeDispatcher) {
            for (path in artPaths) {
                val key = "$path@$decodeSizePx"
                if (get(key) != null) continue
                val loaded = decodeScaled(path, decodeSizePx)
                if (loaded != null) put(key, loaded)
            }
        }
    }

    internal suspend fun decodeScaledAsync(artPath: String, decodeSizePx: Int): ImageBitmap? =
        withContext(decodeDispatcher) { decodeScaled(artPath, decodeSizePx) }

    internal fun decodeScaled(artPath: String, decodeSizePx: Int): ImageBitmap? {
        val srcFile = File(artPath)
        if (!srcFile.isFile) return null

        val useDiskThumb = decodeSizePx <= 128
        val thumbFile = if (useDiskThumb) {
            File(thumbsDir, "${srcFile.nameWithoutExtension}_${decodeSizePx}.png")
        } else null

        // Fast path: disk-cached small thumbnail (< 0.2ms Skia decode)
        if (thumbFile != null && thumbFile.isFile && thumbFile.length() > 0L) {
            decodeWithSkia(thumbFile.readBytes(), decodeSizePx, writeThumbTo = null)?.let { return it }
        }

        val bytes = runCatching { srcFile.readBytes() }.getOrNull() ?: return null
        decodeWithSkia(bytes, decodeSizePx, writeThumbTo = thumbFile)?.let { return it }

        // Fallback to ImageIO if Skia cannot decode exotic image format
        return runCatching {
            val src = ImageIO.read(srcFile) ?: return@runCatching null
            val scaled = if (src.width > decodeSizePx || src.height > decodeSizePx) {
                val ratio = minOf(
                    decodeSizePx.toFloat() / src.width.coerceAtLeast(1),
                    decodeSizePx.toFloat() / src.height.coerceAtLeast(1)
                )
                val w = (src.width * ratio).toInt().coerceAtLeast(1)
                val h = (src.height * ratio).toInt().coerceAtLeast(1)
                BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { out ->
                    val g = out.createGraphics()
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                    g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY)
                    g.drawImage(src, 0, 0, w, h, null)
                    g.dispose()
                }
            } else {
                src
            }
            if (thumbFile != null && !thumbFile.isFile) {
                runCatching { ImageIO.write(scaled, "png", thumbFile) }
            }
            scaled.toComposeImageBitmap()
        }.getOrNull()
    }

    private fun decodeWithSkia(bytes: ByteArray, decodeSizePx: Int, writeThumbTo: File?): ImageBitmap? = runCatching {
        val decoded = SkiaImage.makeFromEncoded(bytes)
        val wSrc = decoded.width.coerceAtLeast(1)
        val hSrc = decoded.height.coerceAtLeast(1)
        val finalImage = if (wSrc > decodeSizePx || hSrc > decodeSizePx) {
            val ratio = minOf(decodeSizePx.toFloat() / wSrc, decodeSizePx.toFloat() / hSrc)
            val w = (wSrc * ratio).toInt().coerceAtLeast(1)
            val h = (hSrc * ratio).toInt().coerceAtLeast(1)
            val surface = SkiaSurface.makeRasterN32Premul(w, h)
            surface.canvas.drawImageRect(
                decoded,
                Rect.makeWH(wSrc.toFloat(), hSrc.toFloat()),
                Rect.makeWH(w.toFloat(), h.toFloat()),
                SamplingMode.MITCHELL,
                null,
                true
            )
            val snapshot = surface.makeImageSnapshot()
            surface.close()
            decoded.close()
            if (writeThumbTo != null && !writeThumbTo.isFile) {
                snapshot.encodeToData(EncodedImageFormat.PNG)?.let { data ->
                    runCatching { writeThumbTo.writeBytes(data.bytes) }
                }
            }
            snapshot
        } else {
            decoded
        }
        finalImage.toComposeImageBitmap()
    }.getOrNull()
}

/**
 * Downscales album covers to [decodeSizePx] using native Skia on a bounded IO dispatcher
 * with RAM + disk thumbnail caching so scrolling track lists stays buttery smooth.
 */
@Composable
fun ArtworkImage(
    artPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    iconSize: Dp = 24.dp,
    decodeSizePx: Int = 160
) {
    val cacheKey = remember(artPath, decodeSizePx) { artPath?.let { "$it@$decodeSizePx" } }
    var bitmap by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { ArtworkBitmapCache.get(it) })
    }

    LaunchedEffect(cacheKey) {
        if (artPath.isNullOrBlank() || cacheKey == null) {
            bitmap = null
            return@LaunchedEffect
        }
        ArtworkBitmapCache.get(cacheKey)?.let {
            bitmap = it
            return@LaunchedEffect
        }
        val loaded = ArtworkBitmapCache.decodeScaledAsync(artPath, decodeSizePx)
        if (loaded != null) {
            ArtworkBitmapCache.put(cacheKey, loaded)
        }
        bitmap = loaded
    }

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
        contentAlignment = Alignment.Center
    ) {
        val current = bitmap
        if (current != null) {
            Image(
                bitmap = current,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

/** Signature scalloped 8-lobe flower/cookie shape from PixelPlayer alpha.40 Home collage. */
val CookieFlowerShape: Shape = GenericShape { size, _ ->
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = minOf(cx, cy)
    val lobes = 8
    val steps = 120
    for (i in 0..steps) {
        val theta = (i.toFloat() / steps) * (2f * PI).toFloat()
        val radius = r * (0.88f + 0.12f * cos(lobes * theta))
        val x = cx + radius * cos(theta)
        val y = cy + radius * sin(theta)
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Authentic Material 3 Expressive wavy seekbar matching mobile PixelPlayer Extended (`alpha40_player.png`).
 *
 * - ZERO composable-body recompositions on playback ticks or animation frames.
 * - Uses `LaunchedEffect(isPlaying)` + `withFrameNanos` instead of `rememberInfiniteTransition()`
 *   so paused playback costs **0 FPS / 0% CPU-GPU**!
 */
@Composable
fun WavySeekBar(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    onSeekTo: (Long) -> Unit,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier,
    thumbRadiusDp: Dp = 7.5.dp
) {
    val dragFractionState = remember { mutableStateOf<Float?>(null) }
    val safeDur = durationMs.coerceAtLeast(1L)

    val ampState = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(260)
    )
    val phaseState = remember { mutableFloatStateOf(0f) }

    // Smooth 120Hz thumb clock between coarse 100ms libmpv polls (0% CPU when paused, 0 recompositions!)
    val smoothPosMs = remember { mutableLongStateOf(positionMsFlow.value) }
    val anchorPosMs = remember { mutableLongStateOf(positionMsFlow.value) }
    val anchorNanos = remember { mutableLongStateOf(System.nanoTime()) }
    val clockPace = remember { mutableFloatStateOf(1f) }

    LaunchedEffect(positionMsFlow, isPlaying) {
        positionMsFlow.collect { reported ->
            val now = System.nanoTime()
            val sinceLast = now - anchorNanos.longValue
            val drift = reported - smoothPosMs.longValue
            anchorPosMs.longValue = reported
            anchorNanos.longValue = now
            if (!isPlaying || abs(drift) >= 300L || sinceLast < 2_000_000L) {
                smoothPosMs.longValue = reported
                clockPace.floatValue = 1f
            } else {
                clockPace.floatValue = (1.0 + drift / 1_000.0).coerceIn(0.85, 1.15).toFloat()
            }
        }
    }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        val twoPi = (2.0 * PI).toFloat()
        val speedRadPerSec = twoPi / 1.6f
        anchorNanos.longValue = System.nanoTime()
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dtNanos = (nanos - lastNanos).coerceIn(0L, 100_000_000L)
                    if (dragFractionState.value == null) {
                        val dt = dtNanos / 1_000_000_000f
                        phaseState.floatValue = (phaseState.floatValue + dt * speedRadPerSec) % twoPi
                        val elapsedMs = (nanos - anchorNanos.longValue).coerceAtLeast(0L) / 1_000_000.0
                        val target = (anchorPosMs.longValue + elapsedMs * clockPace.floatValue).toLong()
                        if (target > smoothPosMs.longValue) {
                            smoothPosMs.longValue = target.coerceAtMost(safeDur)
                        }
                    }
                }
                lastNanos = nanos
            }
        }
    }

    val wavePath = remember { Path() }

    Canvas(
        modifier = modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(safeDur) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekTo((frac * safeDur).toLong())
                }
            }
            .pointerInput(safeDur) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFractionState.value = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFractionState.value = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragFractionState.value?.let { onSeekTo((it * safeDur).toLong()) }
                        dragFractionState.value = null
                    },
                    onDragCancel = { dragFractionState.value = null }
                )
            }
    ) {
        val dragging = dragFractionState.value
        val fraction = (dragging ?: (smoothPosMs.longValue.toFloat() / safeDur)).coerceIn(0f, 1f)
        val effectiveAmp = if (dragging != null) 0f else ampState.value
        val phase = phaseState.floatValue

        val midY = size.height / 2f
        val thumbR = thumbRadiusDp.toPx()
        val strokeW = 4.2.dp.toPx()
        val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
        val thumbX = thumbR + fraction * usableW

        // Remaining flat track
        if (thumbX + thumbR + 4f < size.width - 2f) {
            drawLine(
                color = inactiveColor,
                start = Offset(thumbX + thumbR + 6f, midY),
                end = Offset(size.width - 2f, midY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
        // End dot like mobile PlayerSeekBar
        drawCircle(
            color = activeColor.copy(alpha = 0.7f),
            radius = 2.dp.toPx(),
            center = Offset(size.width - 2f, midY)
        )

        // Played wavy track (reuses single remembered Path, step 5px for half the trig cost)
        val waveEnd = (thumbX - thumbR - 3f).coerceAtLeast(thumbR)
        if (waveEnd > thumbR) {
            if (effectiveAmp < 0.02f) {
                drawLine(
                    color = activeColor,
                    start = Offset(thumbR, midY),
                    end = Offset(waveEnd, midY),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            } else {
                val amplitude = 3.4.dp.toPx() * effectiveAmp
                val wavelength = 30.dp.toPx()
                wavePath.reset()
                val stepPx = 5f
                var x = thumbR
                var first = true
                val twoPi = (2.0 * PI)
                while (x <= waveEnd) {
                    val y = midY + sin((x / wavelength) * twoPi - phase).toFloat() * amplitude
                    if (first) {
                        wavePath.moveTo(x, y)
                        first = false
                    } else {
                        wavePath.lineTo(x, y)
                    }
                    x += stepPx
                }
                val endY = midY + sin((waveEnd / wavelength) * twoPi - phase).toFloat() * amplitude
                wavePath.lineTo(waveEnd, endY)
                drawPath(
                    path = wavePath,
                    color = activeColor,
                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                )
            }
        }

        // Thumb
        drawCircle(
            color = activeColor,
            radius = thumbR,
            center = Offset(thumbX, midY)
        )
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0) {
        String.format(java.util.Locale.ROOT, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(java.util.Locale.ROOT, "%d:%02d", m, s)
    }
}
