package com.pixel.player.desktop.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pixel.player.desktop.data.DesktopSettings
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.RepeatMode
import com.pixel.player.desktop.lyrics.ParsedLyrics
import com.pixel.player.desktop.state.RightPaneTab
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.components.WavySeekBar
import com.pixel.player.desktop.ui.components.formatDurationMs
import com.pixel.player.desktop.ui.lyrics.DesktopLyricsPane
import com.pixel.player.desktop.ui.theme.AlbumPlayerColors
import com.pixel.player.desktop.ui.theme.DesktopFonts
import kotlinx.coroutines.flow.StateFlow

/**
 * Floating mobile-authentic Now Playing card (`alpha40_player.png` + `jeans` lyrics view)
 * sitting in the right pane on wide desktop screens.
 */
@Composable
fun DesktopNowPlayingCard(
    tab: RightPaneTab,
    track: DesktopTrack?,
    lyrics: ParsedLyrics?,
    romanizations: List<String?>,
    queue: List<DesktopTrack>,
    queueIndex: Int,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    settings: DesktopSettings,
    colors: AlbumPlayerColors,
    isLoadingLyrics: Boolean,
    isTranslating: Boolean,
    onSelectTab: (RightPaneTab) -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onOpenSearch: () -> Unit,
    onTranslate: (Boolean) -> Unit,
    onDeleteTranslation: () -> Unit,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    onAdjustOffset: (Int) -> Unit,
    onResetLyrics: () -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onRemoveQueueIndex: (Int) -> Unit,
    onClearQueue: () -> Unit,
    onFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(32.dp),
        color = colors.container
    ) {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) }
        ) { activeTab ->
            when (activeTab) {
                RightPaneTab.PLAYER -> MobilePlayerBody(
                    track = track,
                    positionMsFlow = positionMsFlow,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    settings = settings,
                    colors = colors,
                    activeTab = activeTab,
                    onPlayPause = onPlayPause,
                    onPrev = onPrev,
                    onNext = onNext,
                    onSeekTo = onSeekTo,
                    onToggleShuffle = onToggleShuffle,
                    onCycleRepeat = onCycleRepeat,
                    onToggleFavorite = onToggleFavorite,
                    onVolumeChange = onVolumeChange,
                    onToggleMute = onToggleMute,
                    onOpenLyrics = { onSelectTab(RightPaneTab.LYRICS) },
                    onOpenQueue = { onSelectTab(RightPaneTab.QUEUE) },
                    onFullscreen = onFullscreen
                )
                RightPaneTab.LYRICS -> DesktopLyricsPane(
                    track = track,
                    lyrics = lyrics,
                    romanizations = romanizations,
                    positionMsFlow = positionMsFlow,
                    isPlaying = isPlaying,
                    settings = settings,
                    colors = colors,
                    isLoadingLyrics = isLoadingLyrics,
                    isTranslating = isTranslating,
                    isFullscreen = false,
                    onSeekTo = onSeekTo,
                    onOpenSearch = onOpenSearch,
                    onTranslate = onTranslate,
                    onDeleteTranslation = onDeleteTranslation,
                    onToggleTranslation = onToggleTranslation,
                    onToggleRomanization = onToggleRomanization,
                    onAdjustOffset = onAdjustOffset,
                    onResetLyrics = onResetLyrics,
                    onBackClick = { onSelectTab(RightPaneTab.PLAYER) }
                )
                RightPaneTab.QUEUE -> ColoredQueueBody(
                    queue = queue,
                    currentIndex = queueIndex,
                    colors = colors,
                    onBack = { onSelectTab(RightPaneTab.PLAYER) },
                    onPlayIndex = onPlayQueueIndex,
                    onRemoveIndex = onRemoveQueueIndex,
                    onClear = onClearQueue
                )
            }
        }
    }
}

@Composable
fun MobilePlayerBody(
    track: DesktopTrack?,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    settings: DesktopSettings,
    colors: AlbumPlayerColors,
    activeTab: RightPaneTab,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit,
    onFullscreen: () -> Unit,
    showVolumeRow: Boolean = true,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 22.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Mobile header row: "Playing from Your Mix" + output pill + fullscreen button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Воспроизведение из",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.content.copy(alpha = 0.68f),
                    maxLines = 1
                )
                Text(
                    text = track?.album?.ifBlank { "Ваш микс" } ?: "Ваш микс",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(shape = CircleShape, color = colors.pillContainer) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(Icons.Rounded.Speaker, null, tint = colors.content, modifier = Modifier.size(14.dp))
                    Text("PipeWire", style = MaterialTheme.typography.labelSmall, color = colors.content, maxLines = 1)
                }
            }
            Surface(
                shape = CircleShape,
                color = colors.pillContainer,
                modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onFullscreen)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.OpenInFull, "На весь экран (F)", tint = colors.content, modifier = Modifier.size(16.dp))
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Large rounded album art (`alpha40_player.png`)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            ArtworkImage(
                artPath = track?.artPath,
                contentDescription = track?.title,
                shape = RoundedCornerShape(28.dp),
                iconSize = 68.dp,
                decodeSizePx = 512,
                modifier = Modifier
                    .fillMaxWidth(0.96f)
                    .aspectRatio(1f)
            )
        }

        Spacer(Modifier.height(18.dp))

        // Title & artist
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = track?.title ?: "Ничего не играет",
                fontFamily = DesktopFonts.lyricsFontFor(track?.title.orEmpty()),
                fontSize = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = track?.artist ?: "Выберите трек в медиатеке",
                style = MaterialTheme.typography.titleMedium,
                color = colors.content.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.height(14.dp))

        // Authentic WavySeekBar (leaf collects positionMsFlow!)
        val effDur = durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L
        WavySeekBar(
            positionMsFlow = positionMsFlow,
            durationMs = effDur,
            isPlaying = isPlaying,
            onSeekTo = onSeekTo,
            activeColor = colors.accent,
            inactiveColor = colors.content.copy(alpha = 0.24f),
            modifier = Modifier.fillMaxWidth().height(30.dp)
        )

        // Timestamps + centered quality badge pill (exact mobile layout!)
        PlayerTimeAndBadgeRow(
            positionMsFlow = positionMsFlow,
            durationMs = effDur,
            badge = track?.qualityBadge,
            colors = colors
        )

        Spacer(Modifier.height(16.dp))

        // Exact Mobile Transport Trio: circular Prev/Next + morphing squircle Play/Pause!
        val playRadius by animateDpAsState(
            targetValue = if (isPlaying) 22.dp else 38.dp,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioLowBouncy)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = colors.secondaryButtonContainer,
                modifier = Modifier.size(62.dp).clip(CircleShape).clickable(onClick = onPrev)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SkipPrevious, "Назад", tint = colors.secondaryButtonContent, modifier = Modifier.size(28.dp))
                }
            }
            Surface(
                shape = RoundedCornerShape(playRadius),
                color = colors.playPauseContainer,
                modifier = Modifier.size(width = 88.dp, height = 74.dp).clip(RoundedCornerShape(playRadius)).clickable(onClick = onPlayPause)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        "Воспроизведение",
                        tint = colors.playPauseContent,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = colors.secondaryButtonContainer,
                modifier = Modifier.size(62.dp).clip(CircleShape).clickable(onClick = onNext)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.SkipNext, "Далее", tint = colors.secondaryButtonContent, modifier = Modifier.size(28.dp))
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Exact Mobile 5-Segment Connected Action Bar (`alpha40_player.png`!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SegmentActionButton(
                icon = Icons.Rounded.Shuffle,
                contentDesc = "Перемешивание",
                active = settings.shuffleEnabled,
                isStart = true,
                isEnd = false,
                colors = colors,
                onClick = onToggleShuffle,
                modifier = Modifier.weight(1f)
            )
            SegmentActionButton(
                icon = if (settings.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                contentDesc = "Повтор",
                active = settings.repeatMode != RepeatMode.OFF,
                isStart = false,
                isEnd = false,
                colors = colors,
                onClick = onCycleRepeat,
                modifier = Modifier.weight(1f)
            )
            SegmentActionButton(
                icon = if (track?.isFavorite == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDesc = "Избранное",
                active = track?.isFavorite == true,
                isStart = false,
                isEnd = false,
                colors = colors,
                onClick = onToggleFavorite,
                modifier = Modifier.weight(1f)
            )
            SegmentActionButton(
                icon = Icons.Rounded.Lyrics,
                contentDesc = "Текст (L)",
                active = activeTab == RightPaneTab.LYRICS,
                isStart = false,
                isEnd = false,
                colors = colors,
                onClick = onOpenLyrics,
                modifier = Modifier.weight(1f)
            )
            SegmentActionButton(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDesc = "Очередь (Q)",
                active = activeTab == RightPaneTab.QUEUE,
                isStart = false,
                isEnd = true,
                colors = colors,
                onClick = onOpenQueue,
                modifier = Modifier.weight(1f)
            )
        }

        if (showVolumeRow) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(onClick = onToggleMute, modifier = Modifier.size(30.dp)) {
                    Icon(
                        if (settings.muted || settings.volume <= 0.01f) Icons.AutoMirrored.Rounded.VolumeOff
                        else Icons.AutoMirrored.Rounded.VolumeUp,
                        "Звук (M)",
                        tint = colors.content.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Slider(
                    value = if (settings.muted) 0f else settings.volume,
                    onValueChange = onVolumeChange,
                    colors = SliderDefaults.colors(
                        thumbColor = colors.accent,
                        activeTrackColor = colors.accent,
                        inactiveTrackColor = colors.content.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun PlayerTimeAndBadgeRow(
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    badge: String?,
    colors: AlbumPlayerColors
) {
    val pos by positionMsFlow.collectAsState()
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            formatDurationMs(pos),
            style = MaterialTheme.typography.labelSmall,
            color = colors.content.copy(alpha = 0.78f)
        )
        if (!badge.isNullOrBlank()) {
            Surface(shape = CircleShape, color = colors.pillContainer) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.content.copy(alpha = 0.88f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
        Text(
            formatDurationMs(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = colors.content.copy(alpha = 0.78f)
        )
    }
}

@Composable
private fun SegmentActionButton(
    icon: ImageVector,
    contentDesc: String,
    active: Boolean,
    isStart: Boolean,
    isEnd: Boolean,
    colors: AlbumPlayerColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = if (active) {
        CircleShape
    } else {
        RoundedCornerShape(
            topStart = if (isStart) 24.dp else 8.dp,
            bottomStart = if (isStart) 24.dp else 8.dp,
            topEnd = if (isEnd) 24.dp else 8.dp,
            bottomEnd = if (isEnd) 24.dp else 8.dp
        )
    }
    Surface(
        shape = shape,
        color = if (active) colors.secondaryButtonContainer else colors.pillContainer,
        modifier = modifier.height(48.dp).clip(shape).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (active) colors.secondaryButtonContent else colors.content.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ColoredQueueBody(
    queue: List<DesktopTrack>,
    currentIndex: Int,
    colors: AlbumPlayerColors,
    onBack: () -> Unit,
    onPlayIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onClear: () -> Unit
) {
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            Surface(
                shape = CircleShape,
                color = colors.pillContainer,
                modifier = Modifier.size(38.dp).clip(CircleShape).clickable(onClick = onBack)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "К плееру", tint = colors.content, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Text("Очередь (${queue.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colors.content, modifier = Modifier.weight(1f))
            Text(
                "Очистить",
                style = MaterialTheme.typography.labelMedium,
                color = colors.accent,
                modifier = Modifier.clip(CircleShape).clickable(onClick = onClear).padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 12.dp)) {
            itemsIndexed(queue, key = { idx, t -> "${idx}_${t.id}" }) { idx, track ->
                val isCurrent = idx == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isCurrent) colors.accent.copy(alpha = 0.22f) else colors.pillContainer.copy(alpha = 0.45f))
                        .clickable { onPlayIndex(idx) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(track.artPath, track.title, shape = RoundedCornerShape(8.dp), iconSize = 14.dp, decodeSizePx = 96, modifier = Modifier.size(38.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.bodySmall, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium, color = if (isCurrent) colors.accent else colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.labelSmall, color = colors.content.copy(alpha = 0.65f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { onRemoveIndex(idx) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Убрать", tint = colors.content.copy(alpha = 0.65f), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

/**
 * Full-window immersive split cinema mode (`F`): left side shows the authentic mobile Player card,
 * right side shows giant word-synced lyrics on the same seamless album-colored canvas.
 */
@Composable
fun FullscreenPlayerLyricsOverlay(
    track: DesktopTrack?,
    lyrics: ParsedLyrics?,
    romanizations: List<String?>,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    settings: DesktopSettings,
    colors: AlbumPlayerColors,
    isLoadingLyrics: Boolean,
    isTranslating: Boolean,
    onClose: () -> Unit,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onOpenSearch: () -> Unit,
    onTranslate: (Boolean) -> Unit,
    onDeleteTranslation: () -> Unit,
    onToggleTranslation: () -> Unit,
    onToggleRomanization: () -> Unit,
    onAdjustOffset: (Int) -> Unit,
    onResetLyrics: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(colors.container, colors.container.copy(alpha = 0.94f))
                )
            )
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(32.dp)
        ) {
            MobilePlayerBody(
                track = track,
                positionMsFlow = positionMsFlow,
                durationMs = durationMs,
                isPlaying = isPlaying,
                settings = settings,
                colors = colors,
                activeTab = RightPaneTab.LYRICS,
                onPlayPause = onPlayPause,
                onPrev = onPrev,
                onNext = onNext,
                onSeekTo = onSeekTo,
                onToggleShuffle = onToggleShuffle,
                onCycleRepeat = onCycleRepeat,
                onToggleFavorite = onToggleFavorite,
                onVolumeChange = onVolumeChange,
                onToggleMute = onToggleMute,
                onOpenLyrics = {},
                onOpenQueue = onClose,
                onFullscreen = onClose,
                modifier = Modifier.weight(0.42f).fillMaxHeight()
            )
            DesktopLyricsPane(
                track = track,
                lyrics = lyrics,
                romanizations = romanizations,
                positionMsFlow = positionMsFlow,
                isPlaying = isPlaying,
                settings = settings,
                colors = colors,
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
                onBackClick = onClose,
                modifier = Modifier.weight(0.58f).fillMaxHeight()
            )
        }
    }
}
