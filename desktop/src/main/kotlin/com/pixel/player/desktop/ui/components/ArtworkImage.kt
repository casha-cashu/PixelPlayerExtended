package com.pixel.player.desktop.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object ArtworkBitmapCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(96, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 220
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

    internal fun decodeScaled(artPath: String, decodeSizePx: Int): ImageBitmap? = runCatching {
        val file = File(artPath)
        if (!file.isFile) return@runCatching null
        val src = ImageIO.read(file) ?: return@runCatching null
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
        scaled.toComposeImageBitmap()
    }.getOrNull()
}

/**
 * Downscales album covers to [decodeSizePx] on `Dispatchers.IO` before uploading to Skia GPU memory,
 * avoiding 40-60x wasted VRAM and stutter on Intel UHD / integrated GPUs.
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
        val loaded = withContext(Dispatchers.IO) {
            ArtworkBitmapCache.decodeScaled(artPath, decodeSizePx)
        }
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
 * ZERO composable-body recompositions on playback ticks or animation frames:
 * [positionMsFlow], [ampState], and [phaseState] are read strictly inside the [Canvas] draw lambda,
 * reusing a single remembered [Path].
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
    thumbRadiusDp: Dp = 7.dp
) {
    val positionState = positionMsFlow.collectAsState()
    val dragFractionState = remember { mutableStateOf<Float?>(null) }
    val safeDur = durationMs.coerceAtLeast(1L)

    val ampState = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(320)
    )

    val transition = rememberInfiniteTransition()
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    val zeroPhaseState = remember { mutableFloatStateOf(0f) }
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
        val fraction = (dragging ?: (positionState.value.toFloat() / safeDur)).coerceIn(0f, 1f)
        val effectiveAmp = if (dragging != null) 0f else ampState.value
        val phase = if (isPlaying && dragging == null) phaseState.value else zeroPhaseState.floatValue

        val midY = size.height / 2f
        val thumbR = thumbRadiusDp.toPx()
        val strokeW = 3.6.dp.toPx()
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

        // Played wavy track (reuses single remembered Path)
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
                val amplitude = 4.2.dp.toPx() * effectiveAmp
                val wavelength = 34.dp.toPx()
                wavePath.reset()
                val stepPx = 3f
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
