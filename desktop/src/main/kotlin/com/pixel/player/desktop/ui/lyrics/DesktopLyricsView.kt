package com.pixel.player.desktop.ui.lyrics

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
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
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pixel.player.desktop.data.DesktopSettings
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.lyrics.DesktopLyricsParser
import com.pixel.player.desktop.lyrics.LyricLine
import com.pixel.player.desktop.lyrics.LyricWordCluster
import com.pixel.player.desktop.lyrics.LyricsSearchCandidate
import com.pixel.player.desktop.lyrics.ParsedLyrics
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.theme.AlbumPlayerColors
import com.pixel.player.desktop.ui.theme.DesktopFonts
import kotlinx.coroutines.flow.StateFlow
import java.awt.Desktop
import java.net.URI
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val ImmersiveEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/**
 * Authentic PixelPlayer Extended mobile LyricsSheet experience adapted for desktop:
 * - Rich album-colored HCT background with top & bottom vertical gradient fades.
 * - Floating dark pill header chip with spinning circular album art (draw-phase rotation).
 * - ZERO-recomposition word-by-word clip sweep in `drawWithContent` (reads `positionState.value`
 *   strictly during draw phase so 40ms ticks never recompose `FlowRow` or allocate `Brush`!).
 * - `LyricsFollow` user-scroll hold (pauses auto-scroll for 4s on mouse-wheel / drag scroll).
 * - Animated 3-dot instrumental break bubbles for empty timed lines (`[00:20.76]`).
 * - Floating bottom mobile toolbar: `[←] [Синхронно] [Текст] [✨] [⋮]`.
 */
@Composable
fun DesktopLyricsPane(
    track: DesktopTrack?,
    lyrics: ParsedLyrics?,
    romanizations: List<String?>,
    positionMsFlow: StateFlow<Long>,
    isPlaying: Boolean,
    settings: DesktopSettings,
    colors: AlbumPlayerColors,
    isLoadingLyrics: Boolean,
    isTranslating: Boolean,
    isFullscreen: Boolean,
    onSeekTo: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onTranslate: (Boolean) -> Unit,
    onDeleteTranslation: () -> Unit,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    onAdjustOffset: (Int) -> Unit,
    onResetLyrics: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var showSynced by remember(lyrics?.rawContent) { mutableStateOf(lyrics?.isSynced == true) }
    var showMoreMenu by remember { mutableStateOf(false) }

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

    // Keep State<Long> object without delegating `by` so this pane ONLY recomposes when activeIndex changes!
    val positionState = positionMsFlow.collectAsState()
    val offsetMs = lyrics?.syncOffsetMs ?: 0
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

    // Smooth uninterrupted auto-scroll matching PixelPlayer Extended on mobile
    LaunchedEffect(activeIndex, showSynced, lyrics?.rawContent) {
        if (!showSynced) return@LaunchedEffect
        if (System.currentTimeMillis() < userScrollHoldUntilMs) return@LaunchedEffect
        val lines = lyrics?.syncedLines.orEmpty()
        if (activeIndex !in lines.indices) return@LaunchedEffect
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
                if (abs(delta) > 4f) {
                    val cur = lines[activeIndex]
                    val next = lines.getOrNull(activeIndex + 1)
                    val duration = ((next?.timeMs ?: (cur.timeMs + 1000L)) - cur.timeMs)
                        .coerceIn(320L, 1200L)
                        .toInt()
                    listState.scroll {
                        var prev = 0f
                        AnimationState(0f).animateTo(
                            targetValue = delta,
                            animationSpec = tween(duration, easing = ImmersiveEasing)
                        ) {
                            val d = value - prev
                            val consumed = scrollBy(d)
                            prev = value
                            if (abs(d - consumed) > 0.5f) cancelAnimation()
                        }
                    }
                }
            }
        } finally {
            isProgrammaticScroll = false
        }
    }

    val scrollbarStyle = defaultScrollbarStyle().copy(
        unhoverColor = colors.content.copy(alpha = 0.12f),
        hoverColor = colors.content.copy(alpha = 0.34f),
        thickness = 5.dp
    )

    Box(modifier = modifier.fillMaxSize().background(colors.container)) {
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
                    (settings.lyricsFontSizeSp + 10f).coerceAtMost(44f)
                } else {
                    (settings.lyricsFontSizeSp - 2f).coerceAtLeast(20f)
                }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = if (isFullscreen) 32.dp else 20.dp,
                        end = if (isFullscreen) 36.dp else 24.dp,
                        top = if (isFullscreen) 128.dp else 96.dp,
                        bottom = if (isFullscreen) 160.dp else 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 12.dp else 8.dp)
                ) {
                    itemsIndexed(
                        items = lyrics.syncedLines,
                        key = { idx, line -> "${idx}_${line.timeMs}" }
                    ) { idx, line ->
                        val isActive = idx == activeIndex
                        val dist = if (activeIndex < 0) idx + 1 else abs(idx - activeIndex)
                        DesktopLyricRow(
                            line = line,
                            romanization = romanizations.getOrNull(idx),
                            isActive = isActive,
                            distance = dist,
                            positionState = positionState,
                            isPlaying = isPlaying,
                            syncOffsetMs = offsetMs,
                            baseFontSizeSp = baseSize,
                            showTranslation = settings.showTranslation,
                            showRomanization = settings.showRomanization,
                            showBackgroundVocals = settings.showBackgroundVocals,
                            blurEnabled = settings.lyricsBlurEnabled,
                            colors = colors,
                            onClick = {
                                userScrollHoldUntilMs = 0L
                                onSeekTo((line.timeMs - offsetMs).coerceAtLeast(0L))
                            }
                        )
                    }
                    if (!lyrics.provider.isNullOrBlank()) {
                        item(key = "provider_footer") {
                            Text(
                                text = "Источник: ${lyrics.provider}",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.content.copy(alpha = 0.56f),
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 18.dp)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .clickable {
                                        DesktopLyricsParser.resolveProviderUri(lyrics.provider)?.let { uri ->
                                            runCatching { Desktop.getDesktop().browse(URI(uri)) }
                                        }
                                        Unit
                                    }
                            )
                        }
                    }
                }
                VerticalScrollbar(
                    adapter = rememberScrollbarAdapter(listState),
                    style = scrollbarStyle,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(top = 80.dp, bottom = 84.dp, end = 4.dp)
                )
            }
            else -> {
                val plainListState = rememberLazyListState()
                val plainLines = if (lyrics.plainLines.isNotEmpty()) lyrics.plainLines else lyrics.syncedLines.map { it.text }
                LazyColumn(
                    state = plainListState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 22.dp, end = 26.dp, top = 96.dp, bottom = 108.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(plainLines) { idx, raw ->
                        if (raw.isBlank()) {
                            Spacer(Modifier.height(8.dp))
                        } else {
                            Column {
                                Text(
                                    text = raw,
                                    fontFamily = DesktopFonts.lyricsFontFor(raw),
                                    fontSize = (settings.lyricsFontSizeSp - 5f).coerceAtLeast(17f).sp,
                                    color = colors.content.copy(alpha = 0.90f),
                                    lineHeight = 26.sp
                                )
                                val rom = romanizations.getOrNull(idx)
                                if (settings.showRomanization && !rom.isNullOrBlank()) {
                                    Text(
                                        text = rom,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.content.copy(alpha = 0.64f)
                                    )
                                }
                            }
                        }
                    }
                }
                VerticalScrollbar(
                    adapter = rememberScrollbarAdapter(plainListState),
                    style = scrollbarStyle,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight()
                        .padding(top = 80.dp, bottom = 84.dp, end = 4.dp)
                )
            }
        }

        // Top & bottom mobile gradient fades over lyrics
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(colors.container, Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(94.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, colors.container)))
        )

        // Floating mobile track pill chip with spinning circular album art (top-left)
        if (track != null && !isFullscreen) {
            SpinningTrackChip(
                track = track,
                isPlaying = isPlaying,
                containerColor = colors.controlContainer,
                contentColor = colors.controlContent,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(14.dp)
            )
        }

        // Floating mobile bottom pill toolbar: [←] [Синхронно] [Текст] [✨] [⋮]
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = colors.controlContainer,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onBackClick)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        "Назад",
                        tint = colors.controlContent,
                        modifier = Modifier.size(20.dp)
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
                    onClick = { showSynced = true }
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
                    onClick = { showSynced = false }
                )
            }

            if (lyrics != null) {
                Surface(
                    shape = CircleShape,
                    color = colors.controlContainer,
                    modifier = Modifier
                        .size(44.dp)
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
                                modifier = Modifier.size(20.dp)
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
                        .size(44.dp)
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable { showMoreMenu = true }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.MoreVert, "Меню текста", tint = colors.controlContent, modifier = Modifier.size(20.dp))
                    }
                }
                DropdownMenu(expanded = showMoreMenu, onDismissRequest = { showMoreMenu = false }) {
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

@Composable
private fun SpinningTrackChip(
    track: DesktopTrack,
    isPlaying: Boolean,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    // Keep State<Float> object — read `.value` ONLY inside graphicsLayer so zero recompositions happen!
    val transition = rememberInfiniteTransition()
    val rotationState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )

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
                modifier = Modifier
                    .size(40.dp)
                    .graphicsLayer {
                        rotationZ = if (isPlaying) rotationState.value else 0f
                    }
            )
            Column(Modifier.widthIn(max = 200.dp)) {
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
    onClick: () -> Unit
) {
    val bg by animateColorAsState(if (active) activeBg else inactiveBg, tween(220))
    val fg by animateColorAsState(if (active) activeFg else inactiveFg, tween(220))
    Surface(
        shape = CircleShape,
        color = bg,
        modifier = Modifier
            .height(44.dp)
            .clip(CircleShape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 16.dp)) {
            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1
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
    val transition = rememberInfiniteTransition()
    val phaseState = transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        )
    )
    Canvas(modifier = modifier.size(width = 56.dp, height = 24.dp)) {
        val phase = if (isPlaying) phaseState.value else 0f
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
    showTranslation: Boolean,
    showRomanization: Boolean,
    showBackgroundVocals: Boolean,
    blurEnabled: Boolean,
    colors: AlbumPlayerColors,
    onClick: () -> Unit
) {
    // Instrumental break blank timed line (e.g. `[00:20.76]` in `.lrc`)
    if (line.text.isBlank() && line.backgroundText.isNullOrBlank()) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                InstrumentalBreakDots(color = colors.accent, isPlaying = isPlaying)
            }
        } else {
            Spacer(Modifier.height(6.dp))
        }
        return
    }

    val targetAlpha = when {
        isActive -> 1f
        distance == 1 -> 0.52f
        distance == 2 -> 0.32f
        else -> 0.18f
    }
    val targetScale = when {
        isActive -> 1.03f
        distance == 1 -> 0.96f
        else -> 0.91f
    }
    val targetBlur = if (blurEnabled && !isActive && distance > 0) (distance * 1.1f).coerceAtMost(3.5f).dp else 0.dp
    val targetVertPad = if (isActive) 14.dp else 5.dp

    val alphaState = animateFloatAsState(targetAlpha, spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioNoBouncy))
    val scaleState = animateFloatAsState(targetScale, spring(stiffness = Spring.StiffnessVeryLow, dampingRatio = Spring.DampingRatioMediumBouncy))
    val blur by animateDpAsState(targetBlur, tween(340))
    val padV by animateDpAsState(targetVertPad, spring(stiffness = Spring.StiffnessLow, dampingRatio = Spring.DampingRatioLowBouncy))

    val inactiveTint = colors.content.copy(alpha = 0.72f)
    val lineColor by animateColorAsState(if (isActive) colors.accent else inactiveTint, tween(280))
    val clusters = remember(line.words) {
        if (line.hasRealWordTimings) DesktopLyricsParser.clusterWords(line.words) else emptyList()
    }
    val fontFamily = remember(line.text) { DesktopFonts.lyricsFontFor(line.text) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(onClick = onClick)
            .graphicsLayer {
                alpha = alphaState.value
                scaleX = scaleState.value
                scaleY = scaleState.value
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .then(if (blur > 0.4.dp) Modifier.blur(blur) else Modifier)
            .padding(vertical = padV, horizontal = 6.dp)
            .padding(end = 16.dp)
    ) {
        if (clusters.isNotEmpty() && isActive) {
            // ZERO recompositions on playback ticks: positionState.value is ONLY read in drawWithContent/graphicsLayer!
            FlowRow(
                horizontalArrangement = Arrangement.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                clusters.forEachIndexed { idx, cluster ->
                    val trailingSpace = clusters.getOrNull(idx + 1)?.hasLeadingSpace == true
                    ActiveWordSweepCluster(
                        cluster = cluster,
                        hasTrailingSpace = trailingSpace,
                        positionState = positionState,
                        syncOffsetMs = syncOffsetMs,
                        fontSizeSp = baseFontSizeSp,
                        fontFamily = fontFamily,
                        accentColor = colors.accent,
                        unsungColor = colors.content.copy(alpha = 0.36f)
                    )
                }
            }
        } else if (line.text.isNotBlank()) {
            Text(
                text = line.text,
                fontFamily = fontFamily,
                fontSize = baseFontSizeSp.sp,
                fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.Bold,
                lineHeight = (baseFontSizeSp * 1.22f).sp,
                color = lineColor
            )
        }

        if (showRomanization && !romanization.isNullOrBlank()) {
            Text(
                text = romanization,
                fontFamily = DesktopFonts.GoogleSansFlex,
                fontSize = (baseFontSizeSp * 0.54f).sp,
                color = lineColor.copy(alpha = 0.80f),
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        if (showBackgroundVocals && !line.backgroundText.isNullOrBlank()) {
            Text(
                text = "(${line.backgroundText})",
                fontFamily = DesktopFonts.lyricsFontFor(line.backgroundText),
                fontSize = (baseFontSizeSp * 0.68f).sp,
                fontWeight = FontWeight.Medium,
                color = lineColor.copy(alpha = 0.72f),
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        if (showTranslation && !line.translation.isNullOrBlank()) {
            Text(
                text = line.translation,
                fontFamily = DesktopFonts.lyricsFontFor(line.translation),
                fontSize = (baseFontSizeSp * 0.60f).sp,
                lineHeight = (baseFontSizeSp * 0.76f).sp,
                color = colors.content.copy(alpha = if (isActive) 0.82f else 0.56f),
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        if (showTranslation && showBackgroundVocals && !line.backgroundTranslation.isNullOrBlank()) {
            Text(
                text = "(${line.backgroundTranslation})",
                fontFamily = DesktopFonts.lyricsFontFor(line.backgroundTranslation),
                fontSize = (baseFontSizeSp * 0.52f).sp,
                color = colors.content.copy(alpha = 0.52f),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/**
 * Draw-phase horizontal word sweep matching the `jeans` mobile screenshot:
 * draws unsung text underneath and clips the accent foreground layer inside `drawWithContent`.
 * ZERO composable recompositions on 40ms `positionMsFlow` updates!
 */
@Composable
private fun ActiveWordSweepCluster(
    cluster: LyricWordCluster,
    hasTrailingSpace: Boolean,
    positionState: State<Long>,
    syncOffsetMs: Int,
    fontSizeSp: Float,
    fontFamily: FontFamily,
    accentColor: Color,
    unsungColor: Color
) {
    val startMs = cluster.words.first().startMs
    val endMs = cluster.words.last().endMs
    val durMs = (endMs - startMs).coerceAtLeast(1L)
    val label = remember(cluster, hasTrailingSpace) {
        if (hasTrailingSpace) cluster.text + " " else cluster.text
    }

    Box(
        modifier = Modifier.graphicsLayer {
            val eff = (positionState.value + syncOffsetMs).coerceAtLeast(0L)
            val active = eff in startMs..endMs
            val s = if (active) 1.04f else 1f
            scaleX = s
            scaleY = s
            translationY = if (active) -1.2f else 0f
        }
    ) {
        Text(
            text = label,
            fontFamily = fontFamily,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = (fontSizeSp * 1.22f).sp,
            color = unsungColor
        )
        Text(
            text = label,
            fontFamily = fontFamily,
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = (fontSizeSp * 1.22f).sp,
            color = accentColor,
            modifier = Modifier.drawWithContent {
                val eff = (positionState.value + syncOffsetMs).coerceAtLeast(0L)
                val progress = when {
                    eff < startMs -> 0f
                    eff >= endMs -> 1f
                    else -> ((eff - startMs).toFloat() / durMs).coerceIn(0f, 1f)
                }
                if (progress > 0f) {
                    clipRect(right = size.width * progress) {
                        this@drawWithContent.drawContent()
                    }
                }
            }
        )
    }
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
