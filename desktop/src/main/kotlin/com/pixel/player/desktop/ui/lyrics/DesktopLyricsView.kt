package com.pixel.player.desktop.ui.lyrics

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.pixel.player.desktop.audio.PlaybackSnapshot
import com.pixel.player.desktop.data.DesktopSettings
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.RepeatMode
import com.pixel.player.desktop.lyrics.DesktopLyricsParser
import com.pixel.player.desktop.lyrics.LyricLine
import com.pixel.player.desktop.lyrics.LyricWordCluster
import com.pixel.player.desktop.lyrics.LyricsSearchCandidate
import com.pixel.player.desktop.lyrics.ParsedLyrics
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.components.WaveformSeekBar
import com.pixel.player.desktop.ui.components.formatDurationMs
import com.pixel.player.desktop.ui.theme.DesktopFonts
import java.awt.Desktop
import java.net.URI
import kotlin.math.abs

private val ImmersiveEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun DesktopLyricsPane(
    track: DesktopTrack?,
    lyrics: ParsedLyrics?,
    romanizations: List<String?>,
    playback: PlaybackSnapshot,
    settings: DesktopSettings,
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
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    var showSyncMenu by remember { mutableStateOf(false) }

    val effectivePosMs = (playback.positionMs + (lyrics?.syncOffsetMs ?: 0)).coerceAtLeast(0L)
    val activeIndex = remember(lyrics, effectivePosMs) {
        val lines = lyrics?.syncedLines.orEmpty()
        if (lines.isEmpty()) -1
        else lines.indexOfLast { effectivePosMs >= it.timeMs }.coerceAtLeast(-1)
    }

    // Smooth uninterrupted auto-scroll matching PixelPlayer Extended (no landingSpring hijack, no snap jerks)
    LaunchedEffect(activeIndex, lyrics?.rawContent) {
        val lines = lyrics?.syncedLines.orEmpty()
        if (activeIndex !in lines.indices) return@LaunchedEffect
        val info = listState.layoutInfo
        val viewportH = (info.viewportEndOffset - info.viewportStartOffset).coerceAtLeast(1)
        val targetOffset = (viewportH * 0.34f).toInt()
        val visible = info.visibleItemsInfo.firstOrNull { it.index == activeIndex }
        if (visible == null) {
            listState.animateScrollToItem(activeIndex, -targetOffset)
        } else {
            val delta = (visible.offset - targetOffset).toFloat()
            if (abs(delta) > 4f) {
                val cur = lines[activeIndex]
                val next = lines.getOrNull(activeIndex + 1)
                val duration = ((next?.timeMs ?: (cur.timeMs + 1000L)) - cur.timeMs)
                    .coerceIn(300L, 1400L)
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
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Lyrics toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (lyrics?.provider != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.clickable {
                        DesktopLyricsParser.resolveProviderUri(lyrics.provider)?.let { uri ->
                            runCatching { Desktop.getDesktop().browse(URI(uri)) }
                        }
                    }
                ) {
                    Text(
                        text = buildString {
                            append(lyrics.provider)
                            if (lyrics.isWordSynced) append(" · WORD")
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.weight(1f))

            if (track != null) {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Rounded.Search, "Найти текст", modifier = Modifier.size(18.dp))
                }
                if (lyrics != null) {
                    IconButton(
                        onClick = { onTranslate(lyrics.hasTranslation) },
                        enabled = !isTranslating,
                        modifier = Modifier.size(32.dp)
                    ) {
                        if (isTranslating) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(
                                imageVector = if (lyrics.hasTranslation) Icons.Rounded.Refresh else Icons.Rounded.AutoAwesome,
                                contentDescription = if (lyrics.hasTranslation) "Перегенерировать перевод" else "Перевести через Gemini",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showSyncMenu = true },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.Tune, "Настройки текста", modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(
                            expanded = showSyncMenu,
                            onDismissRequest = { showSyncMenu = false }
                        ) {
                            if (lyrics.hasTranslation) {
                                DropdownMenuItem(
                                    text = { Text(if (settings.showTranslation) "Скрыть перевод" else "Показать перевод") },
                                    leadingIcon = { Icon(Icons.Rounded.Translate, null) },
                                    onClick = {
                                        onToggleTranslation()
                                        showSyncMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Удалить перевод") },
                                    leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null) },
                                    onClick = {
                                        onDeleteTranslation()
                                        showSyncMenu = false
                                    }
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(if (settings.showRomanization) "Скрыть романизацию" else "Показать романизацию") },
                                onClick = {
                                    onToggleRomanization()
                                    showSyncMenu = false
                                }
                            )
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
                                onClick = {
                                    onResetLyrics()
                                    showSyncMenu = false
                                }
                            )
                        }
                    }
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = if (isFullscreen) Icons.Rounded.CloseFullscreen else Icons.Rounded.OpenInFull,
                            contentDescription = "Полноэкранный текст (F)",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Body
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                track == null -> {
                    CenterMessage("Включите трек", "Здесь появится пословный текст с переводом Gemini")
                }
                isLoadingLyrics -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                lyrics == null || (!lyrics.isSynced && lyrics.plainLines.isEmpty()) -> {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text("Текст не найден", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Попробуйте найти его вручную среди 6 онлайн-источников.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(onClick = onOpenSearch) {
                            Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Найти текст")
                        }
                    }
                }
                lyrics.isSynced -> {
                    val baseSize = if (isFullscreen) (settings.lyricsFontSizeSp + 8f).coerceAtMost(42f) else (settings.lyricsFontSizeSp - 4f).coerceAtLeast(18f)
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            horizontal = if (isFullscreen) 32.dp else 18.dp,
                            vertical = if (isFullscreen) 120.dp else 72.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(if (isFullscreen) 10.dp else 6.dp)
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
                                positionMs = effectivePosMs,
                                baseFontSizeSp = baseSize,
                                showTranslation = settings.showTranslation,
                                showRomanization = settings.showRomanization,
                                showBackgroundVocals = settings.showBackgroundVocals,
                                blurEnabled = settings.lyricsBlurEnabled,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onClick = {
                                    onSeekTo((line.timeMs - lyrics.syncOffsetMs).coerceAtLeast(0L))
                                }
                            )
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(lyrics.plainLines) { idx, raw ->
                            Column {
                                Text(
                                    text = raw,
                                    fontFamily = DesktopFonts.lyricsFontFor(raw),
                                    fontSize = (settings.lyricsFontSizeSp - 6f).coerceAtLeast(16f).sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                                    lineHeight = 26.sp
                                )
                                val rom = romanizations.getOrNull(idx)
                                if (settings.showRomanization && !rom.isNullOrBlank()) {
                                    Text(
                                        text = rom,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesktopLyricRow(
    line: LyricLine,
    romanization: String?,
    isActive: Boolean,
    distance: Int,
    positionMs: Long,
    baseFontSizeSp: Float,
    showTranslation: Boolean,
    showRomanization: Boolean,
    showBackgroundVocals: Boolean,
    blurEnabled: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val targetAlpha = when {
        isActive -> 1f
        distance == 1 -> 0.56f
        distance == 2 -> 0.36f
        else -> 0.22f
    }
    val targetScale = when {
        isActive -> 1.04f
        distance == 1 -> 0.96f
        else -> 0.91f
    }
    val targetBlur = if (blurEnabled && !isActive && distance > 0) (distance * 0.9f).coerceAtMost(3.2f).dp else 0.dp
    val targetVertPad = if (isActive) 12.dp else 5.dp

    val alpha by animateFloatAsState(targetAlpha, tween(360, easing = ImmersiveEasing))
    val scale by animateFloatAsState(targetScale, tween(420, easing = ImmersiveEasing))
    val blur by animateDpAsState(targetBlur, tween(360))
    val padV by animateDpAsState(targetVertPad, tween(380, easing = ImmersiveEasing))
    val lineColor by animateColorAsState(
        if (isActive) accentColor else MaterialTheme.colorScheme.onSurface,
        tween(280)
    )

    val clusters = remember(line.words) {
        if (line.hasRealWordTimings) DesktopLyricsParser.clusterWords(line.words) else emptyList()
    }
    val fontFamily = remember(line.text) { DesktopFonts.lyricsFontFor(line.text) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0.5f)
            }
            .then(if (blur > 0.2.dp) Modifier.blur(blur) else Modifier)
            .padding(vertical = padV, horizontal = 8.dp)
    ) {
        if (clusters.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.Start,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                clusters.forEach { cluster ->
                    DesktopWordCluster(
                        cluster = cluster,
                        positionMs = positionMs,
                        isLineActive = isActive,
                        fontSizeSp = baseFontSizeSp,
                        fontFamily = fontFamily,
                        accentColor = accentColor,
                        inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isActive) 0.42f else 0.9f)
                    )
                }
            }
        } else if (line.text.isNotBlank()) {
            Text(
                text = line.text,
                fontFamily = fontFamily,
                fontSize = baseFontSizeSp.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                lineHeight = (baseFontSizeSp * 1.24f).sp,
                color = lineColor
            )
        }

        if (showRomanization && !romanization.isNullOrBlank()) {
            Text(
                text = romanization,
                fontFamily = DesktopFonts.GoogleSansFlex,
                fontSize = (baseFontSizeSp * 0.56f).sp,
                color = lineColor.copy(alpha = 0.78f),
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        if (showBackgroundVocals && !line.backgroundText.isNullOrBlank()) {
            Text(
                text = "(${line.backgroundText})",
                fontFamily = DesktopFonts.lyricsFontFor(line.backgroundText),
                fontSize = (baseFontSizeSp * 0.70f).sp,
                fontWeight = FontWeight.Medium,
                color = lineColor.copy(alpha = 0.72f),
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        if (showTranslation && !line.translation.isNullOrBlank()) {
            Text(
                text = line.translation,
                fontFamily = DesktopFonts.lyricsFontFor(line.translation),
                fontSize = (baseFontSizeSp * 0.62f).sp,
                lineHeight = (baseFontSizeSp * 0.78f).sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isActive) 0.78f else 0.55f),
                modifier = Modifier.padding(top = 3.dp)
            )
        }

        if (showTranslation && showBackgroundVocals && !line.backgroundTranslation.isNullOrBlank()) {
            Text(
                text = "(${line.backgroundTranslation})",
                fontFamily = DesktopFonts.lyricsFontFor(line.backgroundTranslation),
                fontSize = (baseFontSizeSp * 0.54f).sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.52f),
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

@Composable
private fun DesktopWordCluster(
    cluster: LyricWordCluster,
    positionMs: Long,
    isLineActive: Boolean,
    fontSizeSp: Float,
    fontFamily: androidx.compose.ui.text.font.FontFamily,
    accentColor: Color,
    inactiveColor: Color
) {
    val startMs = cluster.words.first().startMs
    val endMs = cluster.words.last().endMs
    val progress = when {
        !isLineActive -> 0f
        positionMs < startMs -> 0f
        positionMs >= endMs -> 1f
        else -> ((positionMs - startMs).toFloat() / (endMs - startMs).coerceAtLeast(1L)).coerceIn(0f, 1f)
    }
    val wordActive = isLineActive && positionMs in startMs..endMs
    val wordScale by animateFloatAsState(
        targetValue = if (wordActive) 1.055f else 1f,
        animationSpec = tween(220, easing = ImmersiveEasing)
    )
    val wordColor by animateColorAsState(
        targetValue = when {
            !isLineActive -> inactiveColor
            progress >= 0.99f -> accentColor
            wordActive -> accentColor
            else -> inactiveColor
        },
        animationSpec = tween(140)
    )
    val leading = if (cluster.hasLeadingSpace) " " else ""

    Text(
        text = leading + cluster.text,
        fontFamily = fontFamily,
        fontSize = fontSizeSp.sp,
        fontWeight = if (wordActive || progress >= 0.99f) FontWeight.ExtraBold else FontWeight.SemiBold,
        lineHeight = (fontSizeSp * 1.24f).sp,
        color = wordColor,
        modifier = Modifier.graphicsLayer {
            scaleX = wordScale
            scaleY = wordScale
            translationY = if (wordActive) -1.5f else 0f
        }
    )
}

@Composable
fun FullscreenLyricsOverlay(
    track: DesktopTrack?,
    lyrics: ParsedLyrics?,
    romanizations: List<String?>,
    waveform: List<Float>,
    playback: PlaybackSnapshot,
    settings: DesktopSettings,
    isLoadingLyrics: Boolean,
    isTranslating: Boolean,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenSearch: () -> Unit,
    onTranslate: (Boolean) -> Unit,
    onDeleteTranslation: () -> Unit,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    onAdjustOffset: (Int) -> Unit,
    onResetLyrics: () -> Unit
) {
    val bgTop = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    val bgBottom = MaterialTheme.colorScheme.background

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
    ) {
        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(20.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f), CircleShape)
        ) {
            Icon(Icons.Rounded.Close, "Закрыть полноэкранный режим (Esc)")
        }

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Large artwork + controls
            Column(
                modifier = Modifier.widthIn(max = 420.dp).weight(0.42f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                ArtworkImage(
                    artPath = track?.artPath,
                    contentDescription = track?.title,
                    shape = RoundedCornerShape(28.dp),
                    iconSize = 72.dp,
                    modifier = Modifier.size(340.dp)
                )
                Spacer(Modifier.height(24.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = track?.title.orEmpty(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track?.artist.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (track != null) {
                        IconButton(onClick = onToggleFavorite) {
                            Icon(
                                imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Избранное",
                                tint = if (track.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                val dur = playback.durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 1L
                val frac = (playback.positionMs.toFloat() / dur.coerceAtLeast(1L)).coerceIn(0f, 1f)
                WaveformSeekBar(
                    peaks = waveform,
                    progress = frac,
                    onSeekFraction = { onSeekTo((it * dur).toLong()) },
                    activeColor = MaterialTheme.colorScheme.primary,
                    inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(formatDurationMs(playback.positionMs), style = MaterialTheme.typography.labelSmall)
                    Text(track?.qualityBadge.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    Text(formatDurationMs(dur), style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(18.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(
                            Icons.Rounded.Shuffle, "Перемешивание",
                            tint = if (settings.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onPrevious, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, "Назад", modifier = Modifier.size(30.dp))
                    }
                    FilledIconButton(
                        onClick = onPlayPause,
                        modifier = Modifier.size(64.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(
                            if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            "Воспроизведение",
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.SkipNext, "Далее", modifier = Modifier.size(30.dp))
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            if (settings.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            "Повтор",
                            tint = if (settings.repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Right: Large word-synced lyrics
            Box(modifier = Modifier.weight(0.58f).fillMaxHeight()) {
                DesktopLyricsPane(
                    track = track,
                    lyrics = lyrics,
                    romanizations = romanizations,
                    playback = playback,
                    settings = settings,
                    isLoadingLyrics = isLoadingLyrics,
                    isTranslating = isTranslating,
                    isFullscreen = true,
                    onSeekTo = onSeekTo,
                    onOpenSearch = onOpenSearch,
                    onTranslate = onTranslate,
                    onDeleteTranslation = onDeleteTranslation,
                    onToggleTranslation = onToggleTranslation,
                    onToggleRomanization = onToggleRomanization,
                    onAdjustOffset = onAdjustOffset,
                    onResetLyrics = onResetLyrics,
                    onToggleFullscreen = onClose
                )
            }
        }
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
                        LazyColumn(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(results, key = { it.id }) { item ->
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth().clickable { onPick(item) }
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
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterMessage(title: String, subtitle: String) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}
