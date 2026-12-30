package com.pixel.player.desktop.ui.lyrics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.runtime.Stable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlin.math.exp
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageBitmapConfig
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.Paint as SkiaPaint
import org.jetbrains.skia.Surface as SkiaSurface
import com.pixel.player.desktop.data.DesktopSettings
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.lyrics.DesktopLyricsParser
import com.pixel.player.desktop.lyrics.LyricLine
import com.pixel.player.desktop.lyrics.LyricWordCluster
import com.pixel.player.desktop.lyrics.LyricsSearchCandidate
import com.pixel.player.desktop.lyrics.ParsedLyrics
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.components.WavySeekBar
import com.pixel.player.desktop.ui.theme.AlbumPlayerColors
import com.pixel.player.desktop.ui.theme.DesktopFonts
import kotlinx.coroutines.flow.StateFlow
import java.awt.Desktop
import java.net.URI
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

private val ImmersiveEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private const val SWEEP_FEATHER_EM = 0.50f
private const val BG_VOCALS_ALPHA = 0.78f
private const val SCROLL_STIFFNESS = 130f
private const val ACTIVE_WORD_SWELL_EDGE_MS = 150L
private const val ACTIVE_WORD_SCALE_DELTA = 0.045f
private const val ACTIVE_WORD_MIN_SCALE_DELTA = 0.018f
private const val ACTIVE_WORD_LIFT_DP = 1.5f
private const val GLOW_MIN_HOLD_MS = 900L
private const val GLOW_FULL_HOLD_MS = 2_000L
private const val GLOW_DELAY_MS = 200f
private const val GLOW_FADE_MS = 500L
private const val SEEK_THRESHOLD_MS = 300L
private const val NANOS_PER_MS = 1_000_000.0

/**
 * Port of Android `LyricsMotion.kt` `landingSpring`: a critically damped spring that matches
 * any existing scroll velocity so interrupted scrolls never overshoot or come back.
 */
internal fun landingSpring(distancePx: Float, velocity: Float): SpringSpec<Float> {
    val approachRate = if (distancePx == 0f) 0f else (velocity / distancePx).coerceAtLeast(0f)
    return spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = maxOf(SCROLL_STIFFNESS, approachRate * approachRate),
        visibilityThreshold = 0.5f
    )
}

/**
 * Port of Android `LyricsMotion.kt` `LyricsClock`: adjusts playback pace gently on small poll
 * drift instead of stepping backward or stalling, and jumps immediately on seeks >= 300ms.
 */
internal class DesktopLyricsClock(startMs: Long) {
    private var exactMs = startMs.coerceAtLeast(0L).toDouble()
    private var pace = 1.0
    private var lastFrameNanos = NO_FRAME

    val positionMs: Long get() = exactMs.toLong()

    fun jumpTo(positionMs: Long) {
        exactMs = positionMs.coerceAtLeast(0L).toDouble()
        pace = 1.0
    }

    fun report(reportedMs: Long) {
        val driftMs = reportedMs - exactMs
        if (abs(driftMs) >= SEEK_THRESHOLD_MS) {
            jumpTo(reportedMs)
        } else {
            pace = (1.0 + driftMs / CATCH_UP_MS).coerceIn(0.85, 1.15)
        }
    }

    fun resume() {
        lastFrameNanos = NO_FRAME
        pace = 1.0
    }

    fun advanceTo(frameNanos: Long, speed: Float) {
        if (lastFrameNanos != NO_FRAME) {
            exactMs += ((frameNanos - lastFrameNanos).coerceAtLeast(0L) / NANOS_PER_MS) * speed * pace
        }
        lastFrameNanos = frameNanos
    }

    private companion object {
        const val NO_FRAME = Long.MIN_VALUE
        const val CATCH_UP_MS = 1_000.0
    }
}

/**
 * Port of Android `LyricsMotion.kt` `LyricsScrollCascade`: lines below the sung line trail
 * the scroll slightly for an organic wave-like feel, using only draw-phase `translationY`.
 */
@Stable
internal class DesktopLyricsScrollCascade {
    private val sampleNanos = LongArray(SAMPLES)
    private val sampleScrolledPx = FloatArray(SAMPLES)
    private var newestSample = 0
    private var sampleCount = 0

    private var scrolledPx = 0f
    private var lastVelocity = 0f
    private var focus = 0f
    private var targetFocus = 0f
    private var frameNanos by mutableLongStateOf(0L)

    var isMoving by mutableStateOf(false)
        private set

    val velocity: Float
        get() = if (isMoving && frameNanos - sampleNanos[newestSample] <= VELOCITY_KEEP_NANOS) lastVelocity else 0f

    fun focusOn(index: Int) {
        targetFocus = index.toFloat()
        if (!isMoving) focus = targetFocus
    }

    fun onScroll(frameNanos: Long, consumedPx: Float, velocity: Float) {
        if (!isMoving) {
            scrolledPx = 0f
            sampleCount = 0
            this.frameNanos = frameNanos
            record(frameNanos - FRAME_NANOS)
            isMoving = true
        }
        advanceTo(frameNanos)
        scrolledPx += consumedPx
        lastVelocity = velocity
        record(frameNanos)
    }

    fun onFrame(frameNanos: Long) {
        advanceTo(frameNanos)
        if (frameNanos - sampleNanos[newestSample] > MAX_TRAILING_LINES * LINE_DELAY_NANOS) {
            isMoving = false
            focus = targetFocus
        }
    }

    fun offsetPx(index: Int, maxPx: Float): Float {
        if (!isMoving) return 0f
        val linesBelow = (index - focus).coerceIn(0f, MAX_TRAILING_LINES)
        val drawnPx = scrolledAt(frameNanos - (linesBelow * LINE_DELAY_NANOS).toLong())
        return (scrolledPx - drawnPx).coerceIn(0f, maxPx)
    }

    private fun advanceTo(frameNanos: Long) {
        val elapsedNanos = (frameNanos - this.frameNanos).coerceAtLeast(0L)
        focus += (targetFocus - focus) * (1f - exp(-elapsedNanos / FOCUS_GLIDE_NANOS))
        this.frameNanos = frameNanos
    }

    private fun record(nanos: Long) {
        newestSample = (newestSample + 1) % SAMPLES
        sampleNanos[newestSample] = nanos
        sampleScrolledPx[newestSample] = scrolledPx
        if (sampleCount < SAMPLES) sampleCount++
    }

    private fun scrolledAt(nanos: Long): Float {
        var newer = newestSample
        if (nanos >= sampleNanos[newer]) return sampleScrolledPx[newer]
        repeat(sampleCount - 1) {
            val older = (newer + SAMPLES - 1) % SAMPLES
            if (nanos >= sampleNanos[older]) {
                val denom = (sampleNanos[newer] - sampleNanos[older]).coerceAtLeast(1L).toFloat()
                val fraction = (nanos - sampleNanos[older]).toFloat() / denom
                return sampleScrolledPx[older] + (sampleScrolledPx[newer] - sampleScrolledPx[older]) * fraction
            }
            newer = older
        }
        return sampleScrolledPx[newer]
    }

    private companion object {
        const val SAMPLES = 64
        const val FRAME_NANOS = 16_666_667L
        const val LINE_DELAY_NANOS = 35_000_000f
        const val MAX_TRAILING_LINES = 6f
        const val FOCUS_GLIDE_NANOS = 80_000_000f
        const val VELOCITY_KEEP_NANOS = 50_000_000L
    }
}

@Composable
private fun LyricsScrollCascadeEffect(cascade: DesktopLyricsScrollCascade) {
    LaunchedEffect(cascade) {
        while (true) {
            snapshotFlow { cascade.isMoving }.first { it }
            while (cascade.isMoving) withFrameNanos(cascade::onFrame)
        }
    }
}

/**
 * Port of Android `LyricsWordHighlight.kt` `resolveWordEmphasisSwell`: continuous breathing
 * envelope sustained across the sung word without twitching.
 */
internal fun resolveWordEmphasisSwell(
    positionMs: Long,
    wordStartMs: Long,
    wordEndMs: Long
): Float {
    if (positionMs < wordStartMs) return 0f
    val totalMs = (wordEndMs - wordStartMs).coerceAtLeast(1L)
    if (positionMs >= wordStartMs + totalMs) return 0f

    val elapsed = (positionMs - wordStartMs).toFloat()
    val edgeMs = (totalMs * 0.28f).coerceIn(1f, ACTIVE_WORD_SWELL_EDGE_MS.toFloat())
    val overallProgress = (elapsed / totalMs.toFloat()).coerceIn(0f, 1f)

    val attack = (elapsed / edgeMs).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val release = ((totalMs - elapsed) / edgeMs).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
    val envelope = minOf(attack, release)
    val arc = 0.72f + 0.28f * sin(overallProgress * PI).toFloat()
    return (envelope * arc).coerceIn(0f, 1f)
}

/** Duration-adaptive scale: +1.8% on fast syllables up to +4.5% on held notes. */
internal fun resolveWordEmphasisScale(
    positionMs: Long,
    wordStartMs: Long,
    wordEndMs: Long
): Float {
    val swell = resolveWordEmphasisSwell(positionMs, wordStartMs, wordEndMs)
    if (swell <= 0f) return 1f
    val durationFactor = (((wordEndMs - wordStartMs) - 180L).toFloat() / 260f).coerceIn(0f, 1f)
    val amplitude = ACTIVE_WORD_MIN_SCALE_DELTA + (ACTIVE_WORD_SCALE_DELTA - ACTIVE_WORD_MIN_SCALE_DELTA) * durationFactor
    return 1f + amplitude * swell
}

private fun smoothStep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Port of Android `LyricsMotion.kt` `resolveWordGlow`: held words softly bloom. */
internal fun resolveWordGlow(positionMs: Long, wordStartMs: Long, wordEndMs: Long): Float {
    val holdMs = (wordEndMs - wordStartMs).toFloat()
    val strength = ((holdMs - GLOW_MIN_HOLD_MS) / (GLOW_FULL_HOLD_MS - GLOW_MIN_HOLD_MS)).coerceIn(0f, 1f)
    if (strength == 0f) return 0f
    val rise = smoothStep((positionMs - wordStartMs - GLOW_DELAY_MS) / (holdMs * 0.5f))
    val fade = smoothStep((wordEndMs + GLOW_FADE_MS - positionMs).toFloat() / GLOW_FADE_MS)
    return strength * rise * fade
}

private class TextLayoutHolder {
    var layout: TextLayoutResult? = null
}

private data class CachedBlurredBitmap(val bitmap: ImageBitmap, val padPx: Int)

/**
 * Skiko/Compose Desktop has NO RenderNode blur cache — running live `BlurEffect` re-executes
 * 2-pass Gaussian shaders across ~12 inactive lyric lines 120×/sec on Intel UHD 620.
 * This LRU cache renders each blurred line ONCE to an offscreen Skia bitmap so playback
 * frames just blit a cached texture at near-zero GPU cost.
 */
internal fun getBlurCacheStats(): Pair<Long, Long> =
    BlurredLyricBitmapCache.cacheHits to BlurredLyricBitmapCache.cacheMisses

private object BlurredLyricBitmapCache {
    private const val MAX_ENTRIES = 80
    private val cache = object : LinkedHashMap<String, CachedBlurredBitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedBlurredBitmap>?): Boolean =
            size > MAX_ENTRIES
    }

    @Volatile var cacheHits: Long = 0L
    @Volatile var cacheMisses: Long = 0L

    fun getOrRender(
        layout: TextLayoutResult,
        text: String,
        blurPx: Int,
        density: Density,
        layoutDirection: LayoutDirection
    ): CachedBlurredBitmap? {
        val w = layout.size.width
        val h = layout.size.height
        if (w <= 0 || h <= 0 || blurPx <= 0) return null
        // Pure white blurred mask keyed ONLY by text + size + blurPx — NEVER color!
        // Theme/palette/focus color transitions reuse the exact same texture via ColorFilter.tint().
        val key = "${text.hashCode()}_${w}x${h}_$blurPx"
        cache[key]?.let {
            cacheHits++
            return it
        }
        cacheMisses++

        val sigma = blurPx.toFloat()
        val pad = (blurPx * 3).coerceAtLeast(4)
        val outW = w + pad * 2
        val outH = h + pad * 2
        if (outW > 2048 || outH > 1024) return null

        val rendered = runCatching {
            val raw = ImageBitmap(w, h, ImageBitmapConfig.Argb8888)
            val composeCanvas = ComposeCanvas(raw)
            CanvasDrawScope().draw(density, layoutDirection, composeCanvas, Size(w.toFloat(), h.toFloat())) {
                drawText(layout, color = Color.White)
            }
            val skiaSurface = SkiaSurface.makeRasterN32Premul(outW, outH)
            val filter = ImageFilter.makeBlur(sigma, sigma, FilterTileMode.DECAL, null, null)
            val paint = SkiaPaint().apply { imageFilter = filter }
            val skiaImg = org.jetbrains.skia.Image.makeFromBitmap(raw.asSkiaBitmap())
            skiaSurface.canvas.drawImage(skiaImg, pad.toFloat(), pad.toFloat(), paint)
            val snapshot = skiaSurface.makeImageSnapshot()
            paint.close()
            filter.close()
            skiaImg.close()
            skiaSurface.close()
            CachedBlurredBitmap(snapshot.toComposeImageBitmap(), pad)
        }.getOrNull() ?: return null

        cache[key] = rendered
        return rendered
    }
}

/**
 * Smooth 120 FPS playback clock powered by [DesktopLyricsClock].
 * - When [everyFrame] is true (word-synced songs), advances smoothly on `withFrameNanos`.
 * - When [everyFrame] is false (line-synced `.lrc`), sleeps until the exact next line start
 *   instead of waking up every display frame!
 * - Costs **0% CPU/GPU when paused**.
 */
@Composable
fun rememberSmoothPlaybackPosition(
    positionMsFlow: StateFlow<Long>,
    isPlaying: Boolean,
    playbackSpeed: Float = 1f,
    lines: List<LyricLine> = emptyList(),
    syncOffsetMs: Int = 0,
    everyFrame: Boolean = true
): State<Long> {
    val clock = remember { DesktopLyricsClock(positionMsFlow.value) }
    val smoothMs = remember { mutableLongStateOf(clock.positionMs) }

    LaunchedEffect(positionMsFlow, lines, syncOffsetMs, isPlaying, playbackSpeed, everyFrame) {
        val speed = playbackSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
        when {
            !isPlaying -> {
                clock.jumpTo(positionMsFlow.value)
                smoothMs.longValue = clock.positionMs
                positionMsFlow.collect { pos ->
                    clock.jumpTo(pos)
                    smoothMs.longValue = clock.positionMs
                }
            }
            everyFrame -> {
                var lastReported = positionMsFlow.value
                clock.resume()
                clock.report(lastReported)
                smoothMs.longValue = clock.positionMs
                while (true) {
                    withFrameNanos { now ->
                        clock.advanceTo(now, speed)
                        val latest = positionMsFlow.value
                        if (latest != lastReported) {
                            lastReported = latest
                            clock.report(latest)
                        }
                        smoothMs.longValue = clock.positionMs
                    }
                }
            }
            else -> {
                positionMsFlow.collectLatest { reported ->
                    val behindMs = clock.positionMs - reported
                    if (behindMs !in 0L until SEEK_THRESHOLD_MS) clock.jumpTo(reported)
                    smoothMs.longValue = clock.positionMs
                    while (true) {
                        val nextMs = lines
                            .firstOrNull { it.timeMs - syncOffsetMs > clock.positionMs }
                            ?.let { it.timeMs - syncOffsetMs }
                            ?: break
                        val waitMs = ((nextMs - clock.positionMs) / speed).toLong().coerceAtLeast(1L)
                        delay(waitMs)
                        clock.jumpTo(nextMs)
                        smoothMs.longValue = nextMs
                    }
                }
            }
        }
    }

    return smoothMs
}

private fun resolveEffectiveAlignment(voice: String?, userAlignment: String, hasDuet: Boolean): String {
    if (!hasDuet || voice.isNullOrBlank()) return userAlignment
    val num = voice.removePrefix("v").removePrefix("V").toIntOrNull() ?: return userAlignment
    return when {
        num >= 1000 -> "center"
        num % 2 == 1 -> "left"
        else -> "right"
    }
}

internal fun resolveDisplayEndTimesMs(lines: List<LyricLine>): LongArray {
    if (lines.isEmpty()) return LongArray(0)
    val endTimes = LongArray(lines.size)
    var nextStartMs = Long.MAX_VALUE
    for (index in lines.indices.reversed()) {
        val line = lines[index]
        val following = lines.getOrNull(index + 1)
        if (following != null && following.timeMs != line.timeMs) {
            nextStartMs = following.timeMs
        }
        val lastWordEnd = maxOf(
            line.words.maxOfOrNull { it.endMs } ?: 0L,
            line.backgroundWords.maxOfOrNull { it.endMs } ?: 0L
        )
        endTimes[index] = maxOf(nextStartMs, line.endMs, lastWordEnd, line.timeMs + 100L)
    }
    return endTimes
}

internal fun resolveActiveLineIndices(
    lines: List<LyricLine>,
    displayEndTimesMs: LongArray,
    effMs: Long
): Set<Int> {
    if (lines.isEmpty()) return emptySet()
    val matching = buildSet {
        for (i in lines.indices) {
            val start = lines[i].timeMs
            val end = displayEndTimesMs.getOrElse(i) { Long.MAX_VALUE }
            if (effMs in start..<end) add(i)
        }
    }
    if (matching.isNotEmpty()) return matching
    val last = lines.indexOfLast { effMs >= it.timeMs }
    return if (last >= 0) setOf(last) else emptySet()
}

/**
 * 1:1 mobile-authentic PixelPlayer Extended LyricsSheet adapted for desktop:
 * - Zero rectangular seam in fullscreen mode (`Color.Transparent` root inside uniform parent).
 * - Soft luminous gradient feather wipe ported from Android `LyricsWordHighlight.kt`
 *   (uses `drawText(layout, brush = ...)` instead of `clipRect`, so negative-bearing letters
 *   like `j` in `jeans` are NEVER clipped, and 0 recompositions happen on playback ticks!).
 * - Single-pair normalized backing vocals with word-by-word animated sweep.
 * - Cached integer-pixel draw-phase `BlurEffect` (zero recompositions on Intel UHD 620).
 * - Static mobile `LyricsTrackChip` (0 wasted GPU repaints while blurred lyrics sit on screen).
 * - No always-visible grey scrollbar inside full-bleed lyrics (mouse-wheel + 4s `LyricsFollow` hold).
 * - Compact mobile Play/Pause squircle + `WavySeekBar` row right above the bottom toolbar when docked.
 */
@Composable
fun DesktopLyricsPane(
    track: DesktopTrack?,
    lyrics: ParsedLyrics?,
    romanizations: List<String?>,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long = 0L,
    isPlaying: Boolean,
    settings: DesktopSettings,
    colors: AlbumPlayerColors,
    isLoadingLyrics: Boolean,
    isTranslating: Boolean,
    isFullscreen: Boolean,
    onPlayPause: () -> Unit = {},
    onSeekTo: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onTranslate: (Boolean) -> Unit,
    onDeleteTranslation: () -> Unit,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    onSetAlignment: (String) -> Unit = {},
    onAdjustOffset: (Int) -> Unit,
    onResetLyrics: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var showSynced by remember(lyrics?.rawContent) { mutableStateOf(lyrics?.isSynced == true) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val hasDuet = remember(lyrics?.syncedLines) {
        lyrics?.syncedLines?.mapNotNull { it.voice }?.distinct()?.size?.let { it >= 2 } == true
    }

    // LyricsFollow: pause auto-scroll for 4s when the user manually scrolls with mouse wheel or drag.
    var isProgrammaticScroll by remember { mutableStateOf(false) }
    var userScrollHoldUntilMs by remember { mutableStateOf(0L) }

    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (scrolling && !isProgrammaticScroll) {
                userScrollHoldUntilMs = System.currentTimeMillis() + 4_000L
            }
        }
    }

    val hasWordTimings = remember(lyrics?.syncedLines) {
        lyrics?.syncedLines?.any { it.hasRealWordTimings || it.hasRealBackgroundWordTimings } == true
    }
    val offsetMs = lyrics?.syncOffsetMs ?: 0
    val positionState = rememberSmoothPlaybackPosition(
        positionMsFlow = positionMsFlow,
        isPlaying = isPlaying,
        playbackSpeed = settings.playbackSpeed,
        lines = lyrics?.syncedLines.orEmpty(),
        syncOffsetMs = offsetMs,
        everyFrame = hasWordTimings
    )
    val cascade = remember(listState) { DesktopLyricsScrollCascade() }
    LyricsScrollCascadeEffect(cascade)
    val maxCascadePx = with(LocalDensity.current) { 42.dp.toPx() }
    val activeIndex by remember(lyrics, offsetMs) {
        derivedStateOf {
            val lines = lyrics?.syncedLines.orEmpty()
            if (lines.isEmpty()) -1
            else {
                val eff = (positionState.value + offsetMs).coerceAtLeast(0L)
                lines.indexOfLast { eff >= it.timeMs }.coerceAtLeast(-1)
            }
        }
    }
    val displayEndTimesMs = remember(lyrics?.syncedLines) {
        resolveDisplayEndTimesMs(lyrics?.syncedLines.orEmpty())
    }
    // Support simultaneous overlapping lines (e.g. TTML L47 + L48 sharing begin=2:49.757) just like mobile!
    // Every active line stays lit until the next line with a different start time begins (or its last word ends).
    val activeIndices by remember(lyrics, displayEndTimesMs, offsetMs) {
        derivedStateOf {
            val lines = lyrics?.syncedLines.orEmpty()
            if (lines.isEmpty()) emptySet()
            else {
                val eff = (positionState.value + offsetMs).coerceAtLeast(0L)
                resolveActiveLineIndices(lines, displayEndTimesMs, eff)
            }
        }
    }

    // Smooth velocity-preserving spring scroll + organic cascade matching mobile PixelPlayer Extended
    LaunchedEffect(activeIndex, showSynced, lyrics?.rawContent) {
        if (!showSynced) return@LaunchedEffect
        if (System.currentTimeMillis() < userScrollHoldUntilMs) return@LaunchedEffect
        val lines = lyrics?.syncedLines.orEmpty()
        if (activeIndex !in lines.indices) return@LaunchedEffect
        cascade.focusOn(activeIndex)
        val info = listState.layoutInfo
        val viewportH = (info.viewportEndOffset - info.viewportStartOffset).coerceAtLeast(1)
        val targetOffset = (viewportH * 0.36f).toInt()
        val visible = info.visibleItemsInfo.firstOrNull { it.index == activeIndex }

        isProgrammaticScroll = true
        try {
            if (visible == null) {
                listState.animateScrollToItem(activeIndex, -targetOffset)
            } else {
                val delta = (visible.offset - targetOffset).toFloat()
                if (abs(delta) > 2f) {
                    val initialVelocity = cascade.velocity
                    val spec = landingSpring(delta, initialVelocity)
                    listState.scroll {
                        var prev = 0f
                        AnimationState(initialValue = 0f, initialVelocity = initialVelocity).animateTo(
                            targetValue = delta,
                            animationSpec = spec
                        ) {
                            val d = value - prev
                            val consumed = scrollBy(d)
                            prev = value
                            cascade.onScroll(lastFrameTimeNanos, consumed, velocity)
                            if (abs(d - consumed) > 0.5f) cancelAnimation()
                        }
                    }
                }
            }
        } finally {
            isProgrammaticScroll = false
        }
    }

    // Zero seam in fullscreen: let parent FullscreenPlayerLyricsOverlay provide ONE uniform surface.
    val rootBg = if (isFullscreen) Color.Transparent else colors.container
    val bottomPaddingForControls = if (isFullscreen) 128.dp else 168.dp

    Box(modifier = modifier.fillMaxSize().background(rootBg)) {
        when {
            track == null -> {
                CenterMessage("Включите трек", "Здесь появится пословный текст с переводом Gemini", colors.content)
            }
            isLoadingLyrics -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.accent)
                }
            }
            lyrics == null || (!lyrics.isSynced && lyrics.plainLines.isEmpty()) -> {
                Column(
                    modifier = Modifier.fillMaxSize().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text("Текст не найден", style = MaterialTheme.typography.titleMedium, color = colors.content)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Поищите вручную среди 6 онлайн-источников.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.content.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onOpenSearch,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.accentContent
                        ),
                        modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                    ) {
                        Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Найти текст")
                    }
                }
            }
            showSynced && lyrics.isSynced -> {
                val baseSize = if (isFullscreen) {
                    (settings.lyricsFontSizeSp + 8f).coerceAtMost(40f)
                } else {
                    (settings.lyricsFontSizeSp - 2f).coerceAtLeast(20f)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (isFullscreen) 28.dp else 20.dp,
                        end = if (isFullscreen) 28.dp else 20.dp,
                        top = if (isFullscreen) 120.dp else 96.dp,
                        bottom = bottomPaddingForControls
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 14.dp else 10.dp)
                ) {
                    itemsIndexed(
                        items = lyrics.syncedLines,
                        key = { idx, line -> "${idx}_${line.timeMs}" },
                        contentType = { _, line -> if (line.text.isBlank()) "break" else "line" }
                    ) { idx, line ->
                        val isActive = idx in activeIndices
                        val dist = when {
                            isActive -> 0
                            activeIndices.isNotEmpty() -> activeIndices.minOf { abs(idx - it) }.coerceAtLeast(1)
                            activeIndex < 0 -> idx + 1
                            else -> abs(idx - activeIndex).coerceAtLeast(1)
                        }
                        val lineAlign = resolveEffectiveAlignment(line.voice, settings.lyricsAlignment, hasDuet)
                        val nextLine = lyrics.syncedLines.getOrNull(idx + 1)
                        val hasTrailingPauseGap = nextLine != null &&
                            line.text.isNotBlank() &&
                            nextLine.text.isNotBlank() &&
                            (nextLine.timeMs - line.endMs) >= 5_000L
                        val motionModifier = Modifier.graphicsLayer {
                            val cascadeY = cascade.offsetPx(idx, maxCascadePx)
                            val info = listState.layoutInfo
                            val item = info.visibleItemsInfo.firstOrNull { it.index == idx }
                            val viewportCenter = (info.viewportEndOffset / 2f).coerceAtLeast(1f)
                            val ratio = item?.let {
                                ((it.offset + it.size / 2f) - viewportCenter) / viewportCenter
                            }?.coerceIn(-1f, 1f) ?: 0f
                            val parallaxY = ratio * ratio * ratio * 24f
                            translationY = cascadeY + parallaxY
                        }
                        DesktopLyricRow(
                            line = line,
                            romanization = romanizations.getOrNull(idx),
                            isActive = isActive,
                            distance = dist,
                            positionState = positionState,
                            isPlaying = isPlaying,
                            syncOffsetMs = offsetMs,
                            baseFontSizeSp = baseSize,
                            lyricsAlignment = lineAlign,
                            hasTrailingPauseGap = hasTrailingPauseGap,
                            showTranslation = settings.showTranslation,
                            showRomanization = settings.showRomanization,
                            showBackgroundVocals = settings.showBackgroundVocals,
                            blurEnabled = settings.lyricsBlurEnabled,
                            blurStrength = settings.lyricsBlurStrength,
                            colors = colors,
                            isFullscreen = isFullscreen,
                            modifier = motionModifier,
                            onClick = {
                                userScrollHoldUntilMs = 0L
                                onSeekTo((line.timeMs - offsetMs).coerceAtLeast(0L))
                            }
                        )
                    }
                    if (!lyrics.provider.isNullOrBlank()) {
                        item(key = "provider_footer") {
                            val footerAlign = when (settings.lyricsAlignment) {
                                "center" -> TextAlign.Center
                                "right" -> TextAlign.Right
                                else -> TextAlign.Left
                            }
                            Text(
                                text = "Источник: ${lyrics.provider}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.content.copy(alpha = 0.54f),
                                textAlign = footerAlign,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable {
                                        val uri = DesktopLyricsParser.resolveProviderUri(lyrics.provider)
                                        if (uri != null) {
                                            runCatching { Desktop.getDesktop().browse(URI(uri)) }.onFailure { }
                                        }
                                    }
                            )
                        }
                    }
                }
            }
            else -> {
                val plainListState = rememberLazyListState()
                val plainLines = if (lyrics.plainLines.isNotEmpty()) lyrics.plainLines else lyrics.syncedLines.map { it.text }
                val textAlign = when (settings.lyricsAlignment) {
                    "center" -> TextAlign.Center
                    "right" -> TextAlign.Right
                    else -> TextAlign.Left
                }
                LazyColumn(
                    state = plainListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 24.dp,
                        end = 24.dp,
                        top = 92.dp,
                        bottom = bottomPaddingForControls
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(plainLines) { idx, raw ->
                        if (raw.isBlank()) {
                            Spacer(Modifier.height(8.dp))
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = raw,
                                    fontFamily = DesktopFonts.lyricsFontFor(raw),
                                    fontSize = (settings.lyricsFontSizeSp - 5f).coerceAtLeast(17f).sp,
                                    color = colors.content.copy(alpha = 0.88f),
                                    lineHeight = 26.sp,
                                    textAlign = textAlign,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                val rom = romanizations.getOrNull(idx)
                                if (settings.showRomanization && !rom.isNullOrBlank()) {
                                    Text(
                                        text = rom,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.content.copy(alpha = 0.62f),
                                        textAlign = textAlign,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top & bottom gradient fades seamlessly matching colors.container
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(80.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(colors.container, Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isFullscreen) 104.dp else 150.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, colors.container)))
        )

        // Static mobile-authentic LyricsTrackInfo chip (no continuous 120Hz spin repainting blurred lyrics!)
        if (track != null && !isFullscreen) {
            LyricsTrackChip(
                track = track,
                containerColor = colors.controlContainer,
                contentColor = colors.controlContent,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
            )
        }

        // Bottom mobile control cluster
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Docked right-pane Lyrics matches mobile `hybrid_font_real_lyrics.png`:
            // pastel squircle Play/Pause + WavySeekBar inside a dark pill container!
            if (!isFullscreen && track != null) {
                val effDur = durationMs.takeIf { it > 0L } ?: track.durationMs
                val cornerRadius by animateDpAsState(
                    targetValue = if (isPlaying) 16.dp else 28.dp,
                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioLowBouncy)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(cornerRadius),
                        color = colors.playPauseContainer,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(cornerRadius))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onPlayPause)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            AnimatedContent(targetState = isPlaying) { playing ->
                                Icon(
                                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    "Воспроизведение",
                                    tint = colors.playPauseContent,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.controlContainer,
                        modifier = Modifier.weight(1f).height(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
                            WavySeekBar(
                                positionMsFlow = positionMsFlow,
                                durationMs = effDur,
                                isPlaying = isPlaying,
                                onSeekTo = onSeekTo,
                                activeColor = colors.accent,
                                inactiveColor = colors.controlContent.copy(alpha = 0.24f),
                                thumbRadiusDp = 6.5.dp,
                                modifier = Modifier.fillMaxWidth().height(28.dp)
                            )
                        }
                    }
                }
            }

            // Floating mobile pill toolbar matching `LyricsFloatingToolbar.kt`:
            // [←] [  Синхронно  ] [ Текст ] [✨] [⋮]
            val iconBtnSize = if (isFullscreen) 46.dp else 40.dp
            val barGap = if (isFullscreen) 8.dp else 6.dp
            Row(
                modifier = if (isFullscreen) Modifier.widthIn(max = 520.dp).fillMaxWidth() else Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(barGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.controlContainer,
                    modifier = Modifier
                        .size(iconBtnSize)
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(onClick = onBackClick)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            "Назад",
                            tint = colors.controlContent,
                            modifier = Modifier.size(if (isFullscreen) 20.dp else 18.dp)
                        )
                    }
                }

                if (lyrics?.isSynced == true) {
                    ToolbarPillButton(
                        label = "Синхронно",
                        active = showSynced,
                        activeBg = colors.accent,
                        activeFg = colors.accentContent,
                        inactiveBg = colors.controlContainer,
                        inactiveFg = colors.controlContent,
                        compact = !isFullscreen,
                        onClick = { showSynced = true },
                        modifier = Modifier.weight(if (isFullscreen) 1f else 1.42f)
                    )
                }
                if (lyrics != null) {
                    ToolbarPillButton(
                        label = "Текст",
                        active = !showSynced || !lyrics.isSynced,
                        activeBg = colors.accent,
                        activeFg = colors.accentContent,
                        inactiveBg = colors.controlContainer,
                        inactiveFg = colors.controlContent,
                        compact = !isFullscreen,
                        onClick = { showSynced = false },
                        modifier = Modifier.weight(if (isFullscreen) 1f else 0.92f)
                    )
                }

                if (lyrics != null) {
                    Surface(
                        shape = CircleShape,
                        color = colors.controlContainer,
                        modifier = Modifier
                            .size(iconBtnSize)
                            .clip(CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(enabled = !isTranslating) {
                                onTranslate(lyrics.hasTranslation)
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isTranslating) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = colors.accent)
                            } else {
                                Icon(
                                    if (lyrics.hasTranslation) Icons.Rounded.Refresh else Icons.Rounded.AutoAwesome,
                                    if (lyrics.hasTranslation) "Перегенерировать перевод" else "Перевести через Gemini",
                                    tint = colors.accent,
                                    modifier = Modifier.size(if (isFullscreen) 20.dp else 18.dp)
                                )
                            }
                        }
                    }
                }

                Box {
                    Surface(
                        shape = CircleShape,
                        color = colors.controlContainer,
                        modifier = Modifier
                            .size(iconBtnSize)
                            .clip(CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { showMoreMenu = true }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.MoreVert, "Меню текста", tint = colors.controlContent, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (showMoreMenu) {
                        DropdownMenu(expanded = true, onDismissRequest = { showMoreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Найти другой текст") },
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                onClick = { onOpenSearch(); showMoreMenu = false }
                            )
                            if (lyrics != null && lyrics.hasTranslation) {
                                DropdownMenuItem(
                                    text = { Text(if (settings.showTranslation) "Скрыть перевод" else "Показать перевод") },
                                    leadingIcon = { Icon(Icons.Rounded.Translate, null) },
                                    onClick = { onToggleTranslation(); showMoreMenu = false }
                                )
                                DropdownMenuItem(
                                    text = { Text("Удалить перевод") },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                    onClick = { onDeleteTranslation(); showMoreMenu = false }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (settings.showRomanization) "Скрыть романизацию" else "Показать романизацию") },
                                onClick = { onToggleRomanization(); showMoreMenu = false }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Выравнивание: Слева" + if (settings.lyricsAlignment == "left") " ✓" else "") },
                                onClick = { onSetAlignment("left"); showMoreMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Выравнивание: По центру" + if (settings.lyricsAlignment == "center") " ✓" else "") },
                                onClick = { onSetAlignment("center"); showMoreMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Выравнивание: Справа" + if (settings.lyricsAlignment == "right") " ✓" else "") },
                                onClick = { onSetAlignment("right"); showMoreMenu = false }
                            )
                            if (lyrics != null) {
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Сдвиг -100 мс (сейчас ${lyrics.syncOffsetMs} мс)") },
                                    onClick = { onAdjustOffset(-100) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Сдвиг +100 мс (сейчас ${lyrics.syncOffsetMs} мс)") },
                                    onClick = { onAdjustOffset(100) }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("Сбросить текст") },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                    onClick = { onResetLyrics(); showMoreMenu = false }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsTrackChip(
    track: DesktopTrack,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 6.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ArtworkImage(
                artPath = track.artPath,
                contentDescription = track.title,
                shape = CircleShape,
                iconSize = 18.dp,
                decodeSizePx = 112,
                modifier = Modifier.size(40.dp)
            )
            Column(Modifier.widthIn(max = 180.dp)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    track.artist,
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                Icons.Rounded.GraphicEq,
                contentDescription = null,
                tint = contentColor.copy(alpha = 0.90f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ToolbarPillButton(
    label: String,
    active: Boolean,
    activeBg: Color,
    activeFg: Color,
    inactiveBg: Color,
    inactiveFg: Color,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg by animateColorAsState(if (active) activeBg else inactiveBg, tween(220))
    val fg by animateColorAsState(if (active) activeFg else inactiveFg, tween(220))
    val corner by animateDpAsState(
        targetValue = if (active) 24.dp else 14.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioNoBouncy)
    )
    Surface(
        shape = RoundedCornerShape(corner),
        color = bg,
        modifier = modifier
            .height(if (compact) 40.dp else 46.dp)
            .clip(RoundedCornerShape(corner))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = if (compact) 8.dp else 16.dp)) {
            Text(
                label,
                style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InstrumentalBreakDots(
    color: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    val phaseState = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = 0L
        val twoPi = (2.0 * PI).toFloat()
        val speed = twoPi / 1.4f
        while (true) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dt = ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    phaseState.floatValue = (phaseState.floatValue + dt * speed) % twoPi
                }
                lastNanos = nanos
            }
        }
    }
    Canvas(modifier = modifier.size(width = 56.dp, height = 24.dp)) {
        val phase = phaseState.floatValue
        val cy = size.height / 2f
        val rBase = 4.5.dp.toPx()
        val gap = 16.dp.toPx()
        val startX = (size.width - gap * 2f) / 2f
        for (i in 0..2) {
            val wave = ((sin((phase - i * 0.9f).toDouble()) + 1.0) * 0.5).toFloat()
            val alpha = 0.35f + 0.65f * wave
            val radius = rBase * (0.82f + 0.32f * wave)
            drawCircle(
                color = color.copy(alpha = alpha),
                radius = radius,
                center = Offset(startX + i * gap, cy - wave * 2.dp.toPx())
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DesktopLyricRow(
    line: LyricLine,
    romanization: String?,
    isActive: Boolean,
    distance: Int,
    positionState: State<Long>,
    isPlaying: Boolean,
    syncOffsetMs: Int,
    baseFontSizeSp: Float,
    lyricsAlignment: String = "center",
    hasTrailingPauseGap: Boolean = false,
    showTranslation: Boolean,
    showRomanization: Boolean,
    showBackgroundVocals: Boolean,
    blurEnabled: Boolean,
    blurStrength: Float = 2.0f,
    colors: AlbumPlayerColors,
    isFullscreen: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val horizAlign = when (lyricsAlignment) {
        "center" -> Alignment.CenterHorizontally
        "right" -> Alignment.End
        else -> Alignment.Start
    }
    val textAlign = when (lyricsAlignment) {
        "center" -> TextAlign.Center
        "right" -> TextAlign.Right
        else -> TextAlign.Left
    }
    val pivotX = when (lyricsAlignment) {
        "center" -> 0.5f
        "right" -> 1f
        else -> 0f
    }

    val cleanBgText = remember(line.backgroundText) {
        line.backgroundText?.let { DesktopLyricsParser.normalizeBackgroundText(it) }?.takeIf { it.isNotBlank() }
    }

    // Instrumental break blank timed line (e.g. `[00:20.76]` in `.lrc`).
    // Always keep consistent height & dim static dots before/after playback so the break never vanishes!
    if (line.text.isBlank() && cleanBgText == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onClick)
                .padding(vertical = 10.dp, horizontal = 8.dp),
            contentAlignment = when (lyricsAlignment) {
                "center" -> Alignment.Center
                "right" -> Alignment.CenterEnd
                else -> Alignment.CenterStart
            }
        ) {
            InstrumentalBreakDots(
                color = if (isActive) colors.accent else colors.content.copy(alpha = 0.32f),
                isPlaying = isActive && isPlaying
            )
        }
        return
    }

    val effectiveDistance = if (isActive) 0 else distance.coerceAtLeast(1)
    val targetAlpha = when {
        isActive -> 1f
        effectiveDistance == 1 -> 0.58f
        else -> 0.30f
    }
    val targetScale = when {
        isActive -> if (isFullscreen) 1.05f else 1.06f
        effectiveDistance == 1 -> 0.95f
        else -> 0.86f
    }
    // Quantize inactive blur to 2 stable levels cached as Skia bitmaps (zero per-frame blur shaders!).
    val blurPx = if (blurEnabled && !isActive && effectiveDistance > 0) {
        when (effectiveDistance) {
            1 -> blurStrength.roundToInt().coerceIn(1, 3)
            else -> (blurStrength * 1.5f).roundToInt().coerceIn(2, 4)
        }
    } else 0

    val alphaState = animateFloatAsState(targetAlpha, spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioNoBouncy))
    val scaleState = animateFloatAsState(targetScale, spring(stiffness = Spring.StiffnessVeryLow, dampingRatio = Spring.DampingRatioMediumBouncy))

    val inactiveTint = colors.content.copy(alpha = 0.72f)
    val lineColorState = animateColorAsState(
        targetValue = if (isActive) colors.accent else inactiveTint,
        animationSpec = spring(stiffness = Spring.StiffnessVeryLow, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "lyricLineColor"
    )
    // Use stable static colors for cached blurred bitmaps so animated color transitions NEVER cause cache misses!
    val stableBlurTextColor = if (isActive) colors.accent else inactiveTint
    val clusters = remember(line.words) {
        if (line.hasRealWordTimings) DesktopLyricsParser.clusterWords(line.words) else emptyList()
    }
    val bgClusters = remember(line.backgroundWords) {
        if (line.hasRealBackgroundWordTimings) DesktopLyricsParser.clusterWords(line.backgroundWords) else emptyList()
    }
    val fontFamily = remember(line.text) { DesktopFonts.lyricsFontFor(line.text) }

    // Avoid forcing full-row offscreen saveLayer when using cached blurred bitmaps (pass alpha directly to drawImage!).
    val useLayerAlpha = blurPx <= 0
    val rowClipMod = if (isActive) Modifier.clip(RoundedCornerShape(14.dp)) else Modifier
    val rowAlphaProvider = remember(alphaState) { { alphaState.value } }
    val mainColorProvider = remember(lineColorState, stableBlurTextColor, blurPx) {
        if (blurPx > 0) ({ stableBlurTextColor }) else ({ lineColorState.value })
    }
    val romanColorProvider = remember(lineColorState, stableBlurTextColor, blurPx) {
        if (blurPx > 0) ({ stableBlurTextColor.copy(alpha = 0.80f) }) else ({ lineColorState.value.copy(alpha = lineColorState.value.alpha * 0.80f) })
    }
    val bgColorProvider = remember(lineColorState, stableBlurTextColor, blurPx) {
        if (blurPx > 0) ({ stableBlurTextColor.copy(alpha = stableBlurTextColor.alpha * BG_VOCALS_ALPHA) })
        else ({ lineColorState.value.copy(alpha = lineColorState.value.alpha * BG_VOCALS_ALPHA) })
    }
    val translationColor = colors.content.copy(alpha = if (isActive) 0.78f else 0.52f)
    val translationColorProvider = remember(translationColor) { { translationColor } }
    val bgTranslationColor = colors.content.copy(alpha = 0.50f)
    val bgTranslationColorProvider = remember(bgTranslationColor) { { bgTranslationColor } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (isFullscreen) 14.dp else 6.dp)
            .then(rowClipMod)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .graphicsLayer {
                if (useLayerAlpha) alpha = alphaState.value
                scaleX = scaleState.value
                scaleY = scaleState.value
                transformOrigin = TransformOrigin(pivotX, 0.5f)
            }
            .padding(vertical = 11.dp, horizontal = 8.dp)
            .padding(bottom = if (hasTrailingPauseGap) 20.dp else 0.dp),
        horizontalAlignment = horizAlign
    ) {
        if (clusters.isNotEmpty() && isActive) {
            SoftFeatherWordFlow(
                clusters = clusters,
                positionState = positionState,
                syncOffsetMs = syncOffsetMs,
                fontSizeSp = baseFontSizeSp,
                fontWeight = FontWeight.Bold,
                fontFamily = fontFamily,
                accentColor = colors.accent,
                unsungColor = colors.content.copy(alpha = 0.26f),
                lyricsAlignment = lyricsAlignment,
                emphasisEnabled = true
            )
        } else if (line.text.isNotBlank()) {
            CachedBlurText(
                text = line.text,
                fontFamily = fontFamily,
                fontSize = baseFontSizeSp.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = (baseFontSizeSp * 1.20f).sp,
                colorProvider = mainColorProvider,
                drawAlphaProvider = if (blurPx > 0) rowAlphaProvider else ({ 1f }),
                textAlign = textAlign,
                blurPx = blurPx,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (showRomanization && !romanization.isNullOrBlank()) {
            CachedBlurText(
                text = romanization,
                fontFamily = DesktopFonts.GoogleSansFlex,
                fontSize = (baseFontSizeSp * 0.54f).sp,
                fontWeight = FontWeight.Normal,
                lineHeight = (baseFontSizeSp * 0.68f).sp,
                colorProvider = romanColorProvider,
                drawAlphaProvider = if (blurPx > 0) rowAlphaProvider else ({ 1f }),
                textAlign = textAlign,
                blurPx = blurPx,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }

        if (showBackgroundVocals && cleanBgText != null) {
            val bgFontSize = (baseFontSizeSp * 0.68f)
            val bgFamily = remember(cleanBgText) { DesktopFonts.lyricsFontFor(cleanBgText) }
            val bgAccent = colors.accent.copy(alpha = colors.accent.alpha * BG_VOCALS_ALPHA)
            if (bgClusters.isNotEmpty() && isActive) {
                SoftFeatherWordFlow(
                    clusters = bgClusters,
                    positionState = positionState,
                    syncOffsetMs = syncOffsetMs,
                    fontSizeSp = bgFontSize,
                    fontWeight = FontWeight.Medium,
                    fontFamily = bgFamily,
                    accentColor = bgAccent,
                    unsungColor = colors.content.copy(alpha = 0.32f),
                    lyricsAlignment = lyricsAlignment,
                    emphasisEnabled = false,
                    wrapWithParens = true,
                    modifier = Modifier.padding(top = 4.dp)
                )
            } else {
                CachedBlurText(
                    text = "($cleanBgText)",
                    fontFamily = bgFamily,
                    fontSize = bgFontSize.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = (bgFontSize * 1.20f).sp,
                    colorProvider = bgColorProvider,
                    drawAlphaProvider = if (blurPx > 0) rowAlphaProvider else ({ 1f }),
                    textAlign = textAlign,
                    blurPx = blurPx,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                )
            }
        }

        if (showTranslation && !line.translation.isNullOrBlank()) {
            CachedBlurText(
                text = line.translation,
                fontFamily = DesktopFonts.lyricsFontFor(line.translation),
                fontSize = (baseFontSizeSp * 0.58f).sp,
                fontWeight = FontWeight.Normal,
                lineHeight = (baseFontSizeSp * 0.74f).sp,
                colorProvider = translationColorProvider,
                drawAlphaProvider = if (blurPx > 0) rowAlphaProvider else ({ 1f }),
                textAlign = textAlign,
                blurPx = blurPx,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }

        if (showTranslation && showBackgroundVocals && !line.backgroundTranslation.isNullOrBlank()) {
            val cleanBgTr = DesktopLyricsParser.normalizeBackgroundText(line.backgroundTranslation)
            CachedBlurText(
                text = "($cleanBgTr)",
                fontFamily = DesktopFonts.lyricsFontFor(cleanBgTr),
                fontSize = (baseFontSizeSp * 0.52f).sp,
                fontWeight = FontWeight.Normal,
                lineHeight = (baseFontSizeSp * 0.66f).sp,
                colorProvider = bgTranslationColorProvider,
                drawAlphaProvider = if (blurPx > 0) rowAlphaProvider else ({ 1f }),
                textAlign = textAlign,
                blurPx = blurPx,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun CachedBlurText(
    text: String,
    fontFamily: FontFamily,
    fontSize: TextUnit,
    fontWeight: FontWeight,
    lineHeight: TextUnit,
    colorProvider: () -> Color,
    drawAlphaProvider: () -> Float = { 1f },
    textAlign: TextAlign,
    blurPx: Int,
    modifier: Modifier = Modifier
) {
    val style = remember(fontFamily, fontSize, fontWeight, lineHeight, textAlign) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = lineHeight,
            textAlign = textAlign
        )
    }
    if (blurPx <= 0) {
        BasicText(
            text = text,
            style = style,
            color = ColorProducer { colorProvider() },
            modifier = modifier
        )
        return
    }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val layoutHolder = remember { TextLayoutHolder() }
    BasicText(
        text = text,
        style = style,
        color = ColorProducer { colorProvider() },
        onTextLayout = { layoutHolder.layout = it },
        modifier = modifier.drawWithContent {
            val layout = layoutHolder.layout
            val cached = if (layout != null) {
                BlurredLyricBitmapCache.getOrRender(layout, text, blurPx, density, layoutDirection)
            } else null
            if (cached != null) {
                val color = colorProvider()
                val effectiveAlpha = (color.alpha * drawAlphaProvider()).coerceIn(0f, 1f)
                drawImage(
                    image = cached.bitmap,
                    topLeft = Offset(-cached.padPx.toFloat(), -cached.padPx.toFloat()),
                    alpha = effectiveAlpha,
                    colorFilter = ColorFilter.tint(color.copy(alpha = 1f))
                )
            } else {
                drawContent()
            }
        }
    )
}

private fun resolveActiveClusterIndex(clusters: List<LyricWordCluster>, effMs: Long): Int {
    if (clusters.isEmpty()) return -1
    var active = -1
    for (i in clusters.indices) {
        val c = clusters[i]
        val start = c.words.first().startMs
        val end = c.words.last().endMs
        if (effMs in start..end) return i
        if (effMs >= start) active = i
    }
    return active
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoftFeatherWordFlow(
    clusters: List<LyricWordCluster>,
    positionState: State<Long>,
    syncOffsetMs: Int,
    fontSizeSp: Float,
    fontWeight: FontWeight,
    fontFamily: FontFamily,
    accentColor: Color,
    unsungColor: Color,
    lyricsAlignment: String,
    emphasisEnabled: Boolean,
    wrapWithParens: Boolean = false,
    modifier: Modifier = Modifier
) {
    val hasTight = remember(clusters) { clusters.drop(1).any { !it.hasLeadingSpace } }
    val itemSpacingDp = if (hasTight) 0.dp else 6.dp
    val arrangement = when (lyricsAlignment) {
        "center" -> Arrangement.spacedBy(itemSpacingDp, Alignment.CenterHorizontally)
        "right" -> Arrangement.spacedBy(itemSpacingDp, Alignment.End)
        else -> Arrangement.spacedBy(itemSpacingDp, Alignment.Start)
    }
    val style = remember(fontFamily, fontSizeSp, fontWeight) {
        TextStyle(
            fontFamily = fontFamily,
            fontSize = fontSizeSp.sp,
            fontWeight = fontWeight,
            lineHeight = (fontSizeSp * 1.20f).sp
        )
    }
    // Ported from mobile LyricsWordHighlight.kt: ONLY the single active word reads positionState!
    val activeClusterIdx by remember(clusters, syncOffsetMs) {
        derivedStateOf {
            resolveActiveClusterIndex(clusters, positionState.value + syncOffsetMs)
        }
    }

    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = arrangement,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        clusters.forEachIndexed { idx, cluster ->
            val rawLabel = buildString {
                if (wrapWithParens && idx == 0) append('(')
                append(cluster.text)
                if (wrapWithParens && idx == clusters.lastIndex) append(')')
            }
            val startPadDp = if (hasTight && idx > 0 && cluster.hasLeadingSpace) 5.dp else 0.dp
            val padMod = if (startPadDp > 0.dp) Modifier.padding(start = startPadDp) else Modifier
            when {
                activeClusterIdx < 0 || idx > activeClusterIdx -> {
                    Text(text = rawLabel, style = style, color = unsungColor, modifier = padMod)
                }
                idx < activeClusterIdx -> {
                    Text(text = rawLabel, style = style, color = accentColor, modifier = padMod)
                }
                else -> {
                    ActiveSoftFeatherWordCluster(
                        cluster = cluster,
                        label = rawLabel,
                        positionState = positionState,
                        syncOffsetMs = syncOffsetMs,
                        fontSizeSp = fontSizeSp,
                        style = style,
                        accentColor = accentColor,
                        unsungColor = unsungColor,
                        emphasisEnabled = emphasisEnabled,
                        modifier = padMod
                    )
                }
            }
        }
    }
}

/**
 * Exact mobile soft-feather horizontal gradient sweep (ported from `LyricsWordHighlight.kt`):
 * mounted ONLY on the single active word being sung. Reads `positionState.value` strictly inside
 * `drawWithContent` / `graphicsLayer` = 0 recompositions while sweeping!
 */
@Composable
private fun ActiveSoftFeatherWordCluster(
    cluster: LyricWordCluster,
    label: String,
    positionState: State<Long>,
    syncOffsetMs: Int,
    fontSizeSp: Float,
    style: TextStyle,
    accentColor: Color,
    unsungColor: Color,
    emphasisEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val startMs = cluster.words.first().startMs
    val endMs = cluster.words.last().endMs
    val durMs = (endMs - startMs).coerceAtLeast(1L)
    val density = LocalDensity.current
    val featherPx = remember(fontSizeSp, density) {
        with(density) { (fontSizeSp.sp).toPx() * SWEEP_FEATHER_EM }
    }
    val layoutHolder = remember { TextLayoutHolder() }

    val maxLiftPx = remember(density) { with(density) { ACTIVE_WORD_LIFT_DP.dp.toPx() } }
    val emphasisModifier = if (emphasisEnabled) {
        Modifier.graphicsLayer {
            val eff = (positionState.value + syncOffsetMs).coerceAtLeast(0L)
            val swell = resolveWordEmphasisSwell(eff, startMs, endMs)
            val s = resolveWordEmphasisScale(eff, startMs, endMs)
            scaleX = s
            scaleY = s
            translationY = -maxLiftPx * swell
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.then(emphasisModifier)) {
        Text(
            text = label,
            style = style,
            color = unsungColor,
            onTextLayout = { layoutHolder.layout = it },
            modifier = Modifier.drawWithContent {
                drawContent()
                val layout = layoutHolder.layout ?: return@drawWithContent
                val eff = (positionState.value + syncOffsetMs).coerceAtLeast(0L)
                when {
                    eff >= endMs -> {
                        drawText(layout, color = accentColor)
                    }
                    eff > startMs -> {
                        val progress = resolveSyllableProgress(cluster, eff)
                        val half = featherPx / 2f
                        val edgeX = -half + (layout.size.width + featherPx) * progress
                        val brush = Brush.horizontalGradient(
                            colors = listOf(accentColor, accentColor.copy(alpha = 0f)),
                            startX = edgeX - half,
                            endX = edgeX + half
                        )
                        val glow = if (emphasisEnabled) resolveWordGlow(eff, startMs, endMs) else 0f
                        val shadow = if (glow > 0.01f) {
                            Shadow(
                                color = accentColor.copy(alpha = 0.45f * glow),
                                offset = Offset.Zero,
                                blurRadius = 16f
                            )
                        } else null
                        drawText(layout, brush = brush, alpha = 1f, shadow = shadow)
                    }
                }
            }
        )
    }
}

private fun resolveSyllableProgress(cluster: LyricWordCluster, effMs: Long): Float {
    val words = cluster.words
    if (words.size == 1) {
        val w = words[0]
        return ((effMs - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    }
    val totalChars = words.sumOf { it.text.length.coerceAtLeast(1) }.toFloat()
    var charsBefore = 0f
    for (w in words) {
        val wLen = w.text.length.coerceAtLeast(1).toFloat()
        if (effMs < w.startMs) return (charsBefore / totalChars).coerceIn(0f, 1f)
        if (effMs <= w.endMs) {
            val local = ((effMs - w.startMs).toFloat() / (w.endMs - w.startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
            return ((charsBefore + wLen * local) / totalChars).coerceIn(0f, 1f)
        }
        charsBefore += wLen
    }
    return 1f
}

@Composable
fun FetchLyricsDesktopDialog(
    track: DesktopTrack,
    isSearching: Boolean,
    results: List<LyricsSearchCandidate>,
    error: String?,
    onSearch: (String, String?) -> Unit,
    onPick: (LyricsSearchCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier.width(600.dp).heightIn(max = 640.dp).padding(24.dp)
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Поиск текста (6 источников)", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Закрыть") }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Название") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = artist,
                        onValueChange = { artist = it },
                        label = { Text("Артист") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { onSearch(title, artist.takeIf { it.isNotBlank() }) },
                        enabled = !isSearching && title.isNotBlank()
                    ) {
                        Text("Найти")
                    }
                }
                Spacer(Modifier.height(16.dp))
                when {
                    isSearching -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                    results.isEmpty() -> Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                        Text(error ?: "Ничего не найдено", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> {
                        val dlgListState = rememberLazyListState()
                        Box(modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                            LazyColumn(
                                state = dlgListState,
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(results, key = { it.id }) { item ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .pointerHoverIcon(PointerIcon.Hand)
                                            .clickable { onPick(item) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text(item.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    "${item.artist} · ${item.album.ifBlank { "Single" }}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = if (item.isWordSynced) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
                                            ) {
                                                Text(
                                                    text = buildString {
                                                        append(item.providerName)
                                                        when {
                                                            item.isWordSynced -> append(" · Word")
                                                            item.isSynced -> append(" · Synced")
                                                            else -> append(" · Plain")
                                                        }
                                                    },
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            VerticalScrollbar(
                                adapter = rememberScrollbarAdapter(dlgListState),
                                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(title: String, subtitle: String, color: Color) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = color)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = color.copy(alpha = 0.72f),
            textAlign = TextAlign.Center
        )
    }
}
