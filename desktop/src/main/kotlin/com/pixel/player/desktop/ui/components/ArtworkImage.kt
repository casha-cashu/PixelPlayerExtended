package com.pixel.player.desktop.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.imageio.ImageIO

object ArtworkBitmapCache {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 120
    }

    fun get(path: String): ImageBitmap? = synchronized(cache) { cache[path] }

    fun put(path: String, bitmap: ImageBitmap) {
        synchronized(cache) { cache[path] = bitmap }
    }
}

@Composable
fun ArtworkImage(
    artPath: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(12.dp),
    iconSize: Dp = 24.dp
) {
    var bitmap by remember(artPath) {
        mutableStateOf(artPath?.let { ArtworkBitmapCache.get(it) })
    }

    LaunchedEffect(artPath) {
        if (artPath.isNullOrBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        ArtworkBitmapCache.get(artPath)?.let {
            bitmap = it
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(artPath)
                if (!file.isFile) return@runCatching null
                ImageIO.read(file)?.toComposeImageBitmap()
            }.getOrNull()
        }
        if (loaded != null) {
            ArtworkBitmapCache.put(artPath, loaded)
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

@Composable
fun WaveformSeekBar(
    peaks: List<Float>,
    progress: Float,
    onSeekFraction: (Float) -> Unit,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier
) {
    val bars = remember(peaks) {
        if (peaks.isNotEmpty()) peaks else List(72) { i ->
            (0.26f + 0.44f * kotlin.math.abs(kotlin.math.sin(i * 0.37f))).coerceIn(0.2f, 0.85f)
        }
    }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val displayProgress = (dragFraction ?: progress).coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeekFraction(frac)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragFraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        dragFraction?.let(onSeekFraction)
                        dragFraction = null
                    },
                    onDragCancel = { dragFraction = null }
                )
            }
    ) {
        val count = bars.size
        val step = size.width / count.coerceAtLeast(1)
        val barWidth = (step * 0.56f).coerceAtLeast(2f)
        val midY = size.height / 2f
        val maxH = size.height * 0.84f

        bars.forEachIndexed { idx, amp ->
            val centerX = idx * step + step / 2f
            val h = (amp.coerceIn(0.12f, 1f) * maxH).coerceAtLeast(4f)
            val frac = idx.toFloat() / count.coerceAtLeast(1)
            val color = if (frac <= displayProgress) activeColor else inactiveColor
            drawRoundRect(
                color = color,
                topLeft = Offset(centerX - barWidth / 2f, midY - h / 2f),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }

        // Playhead indicator pill
        val headX = (displayProgress * size.width).coerceIn(2f, size.width - 2f)
        drawRoundRect(
            color = activeColor,
            topLeft = Offset(headX - 2f, size.height * 0.06f),
            size = Size(4f, size.height * 0.88f),
            cornerRadius = CornerRadius(2f, 2f)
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
