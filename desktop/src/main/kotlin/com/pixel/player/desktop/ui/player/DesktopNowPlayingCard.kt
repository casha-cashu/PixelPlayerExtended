package com.pixel.player.desktop.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.defaultScrollbarStyle
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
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
    onSetAlignment: (String) -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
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
            transitionSpec = {
                (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 18 })
                    .togetherWith(
                        fadeOut(tween(150)) +
                            slideOutVertically(tween(180)) { -it / 24 }
                    )
            },
            label = "rightPaneTab"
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
                    onOpenSearch = onOpenSearch,
                    onTranslate = { onTranslate(lyrics?.hasTranslation == true) },
                    onOpenEqualizer = onOpenEqualizer,
                    onFullscreen = onFullscreen
                )
                RightPaneTab.LYRICS -> DesktopLyricsPane(
                    track = track,
                    lyrics = lyrics,
                    romanizations = romanizations,
                    positionMsFlow = positionMsFlow,
                    durationMs = durationMs,
                    isPlaying = isPlaying,
                    settings = settings,
                    colors = colors,
                    isLoadingLyrics = isLoadingLyrics,
                    isTranslating = isTranslating,
                    isFullscreen = false,
                    onPlayPause = onPlayPause,
                    onSeekTo = onSeekTo,
                    onOpenSearch = onOpenSearch,
                    onTranslate = onTranslate,
                    onDeleteTranslation = onDeleteTranslation,
                    onToggleTranslation = onToggleTranslation,
                    onToggleRomanization = onToggleRomanization,
                    onSetAlignment = onSetAlignment,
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
    onOpenSearch: () -> Unit = {},
    onTranslate: () -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onFullscreen: () -> Unit,
    isFullscreenMode: Boolean = false,
    showVolumeRow: Boolean = true,
    modifier: Modifier = Modifier
) {
    var showMoreMenu by remember { mutableStateOf(false) }
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val compact = maxHeight < 710.dp
        val sideBtnSize = if (compact) 52.dp else 62.dp
        val playW = if (compact) 76.dp else 88.dp
        val playH = if (compact) 62.dp else 74.dp
        val segH = if (compact) 42.dp else 48.dp
        val vPad = if (compact) 14.dp else 18.dp
        val gap = if (compact) 10.dp else 16.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = vPad),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Mobile header row: collapse/expand circle + "Воспроизведение из / <album>" + PipeWire pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isFullscreenMode) {
                    Surface(
                        shape = CircleShape,
                        color = colors.pillContainer,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onFullscreen)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.KeyboardArrowDown, "Свернуть (Esc)", tint = colors.content, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Воспроизведение из",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.content.copy(alpha = 0.72f),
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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.Speaker, null, tint = colors.content, modifier = Modifier.size(14.dp))
                        Text("PipeWire", style = MaterialTheme.typography.labelSmall, color = colors.content, maxLines = 1)
                    }
                }
                if (!isFullscreenMode) {
                    Surface(
                        shape = CircleShape,
                        color = colors.pillContainer,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable(onClick = onFullscreen)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.OpenInFull, "На весь экран (F)", tint = colors.content, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(Modifier.height(gap))

            // Bounded square album art — dynamically fits remaining height so controls NEVER clip!
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val artSide = minOf(maxWidth * 0.96f, maxHeight).coerceAtLeast(108.dp)
                ArtworkImage(
                    artPath = track?.artPath,
                    contentDescription = track?.title,
                    shape = RoundedCornerShape(if (compact) 22.dp else 28.dp),
                    iconSize = (artSide * 0.24f).coerceIn(32.dp, 72.dp),
                    decodeSizePx = 512,
                    modifier = Modifier.size(artSide)
                )
            }

            Spacer(Modifier.height(gap))

            // Title & artist
            Column(modifier = Modifier.fillMaxWidth()) {
                val titleText = track?.title ?: "Ничего не играет"
                var titleOverflows by remember(titleText, isFullscreenMode) { mutableStateOf(false) }
                Text(
                    text = titleText,
                    fontFamily = DesktopFonts.lyricsFontFor(titleText),
                    fontSize = if (isFullscreenMode) 26.sp else if (compact) 21.sp else 23.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { titleOverflows = it.hasVisualOverflow },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (titleOverflows) Modifier.fadingRightEdge(edgeWidth = 22.dp) else Modifier)
                        .then(if (isPlaying && titleOverflows) Modifier.basicMarquee(iterations = Int.MAX_VALUE) else Modifier)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = track?.artist ?: "Выберите трек в медиатеке",
                    style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium,
                    color = colors.content.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.height(if (compact) 8.dp else 14.dp))

            // Authentic WavySeekBar (leaf reads positionMsFlow in draw phase only!)
            val effDur = durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L
            WavySeekBar(
                positionMsFlow = positionMsFlow,
                durationMs = effDur,
                isPlaying = isPlaying,
                onSeekTo = onSeekTo,
                activeColor = colors.accent,
                inactiveColor = colors.content.copy(alpha = 0.24f),
                modifier = Modifier.fillMaxWidth().height(if (compact) 26.dp else 30.dp)
            )

            // Timestamps + centered quality badge pill (exact mobile layout!)
            PlayerTimeAndBadgeRow(
                positionMsFlow = positionMsFlow,
                durationMs = effDur,
                badge = track?.qualityBadge,
                colors = colors
            )

            Spacer(Modifier.height(gap))

            // Exact Mobile Transport Trio: circular Prev/Next + morphing squircle Play/Pause!
            val playRadius by animateDpAsState(
                targetValue = if (isPlaying) 20.dp else 38.dp,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioLowBouncy)
            )
            val prevInteraction = remember { MutableInteractionSource() }
            val prevPressed by prevInteraction.collectIsPressedAsState()
            val prevScale by animateFloatAsState(
                if (prevPressed) 0.92f else 1f,
                spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "prevScale"
            )
            val playInteraction = remember { MutableInteractionSource() }
            val playPressed by playInteraction.collectIsPressedAsState()
            val playScale by animateFloatAsState(
                if (playPressed) 0.92f else 1f,
                spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "playScale"
            )
            val nextInteraction = remember { MutableInteractionSource() }
            val nextPressed by nextInteraction.collectIsPressedAsState()
            val nextScale by animateFloatAsState(
                if (nextPressed) 0.92f else 1f,
                spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
                label = "nextScale"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = colors.secondaryButtonContainer,
                    modifier = Modifier
                        .size(sideBtnSize)
                        .graphicsLayer { scaleX = prevScale; scaleY = prevScale }
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = prevInteraction, indication = null, onClick = onPrev)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.SkipPrevious,
                            "Назад",
                            tint = colors.secondaryButtonContent,
                            modifier = Modifier.size(if (compact) 24.dp else 28.dp)
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(playRadius),
                    color = colors.playPauseContainer,
                    modifier = Modifier
                        .size(width = playW, height = playH)
                        .graphicsLayer { scaleX = playScale; scaleY = playScale }
                        .clip(RoundedCornerShape(playRadius))
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = playInteraction, indication = null, onClick = onPlayPause)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                (fadeIn(tween(150)) + scaleIn(tween(180, easing = FastOutSlowInEasing), initialScale = 0.72f))
                                    .togetherWith(
                                        fadeOut(tween(110)) + scaleOut(tween(120), targetScale = 0.72f)
                                    )
                            },
                            label = "playPauseIcon"
                        ) { playing ->
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                "Воспроизведение",
                                tint = colors.playPauseContent,
                                modifier = Modifier.size(if (compact) 30.dp else 34.dp)
                            )
                        }
                    }
                }
                Surface(
                    shape = CircleShape,
                    color = colors.secondaryButtonContainer,
                    modifier = Modifier
                        .size(sideBtnSize)
                        .graphicsLayer { scaleX = nextScale; scaleY = nextScale }
                        .clip(CircleShape)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .clickable(interactionSource = nextInteraction, indication = null, onClick = onNext)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Rounded.SkipNext,
                            "Далее",
                            tint = colors.secondaryButtonContent,
                            modifier = Modifier.size(if (compact) 24.dp else 28.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(gap))

            // Exact Mobile 6-Segment Connected Action Bar (`alpha40_player.png` + Cyberpunk screenshot!)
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
                    heightDp = segH,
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
                    heightDp = segH,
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
                    heightDp = segH,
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
                    heightDp = segH,
                    onClick = onOpenLyrics,
                    modifier = Modifier.weight(1f)
                )
                SegmentActionButton(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDesc = "Очередь (Q)",
                    active = activeTab == RightPaneTab.QUEUE,
                    isStart = false,
                    isEnd = false,
                    colors = colors,
                    heightDp = segH,
                    onClick = onOpenQueue,
                    modifier = Modifier.weight(1f)
                )
                Box(modifier = Modifier.weight(1f)) {
                    SegmentActionButton(
                        icon = Icons.Rounded.MoreHoriz,
                        contentDesc = "Ещё",
                        active = false,
                        isStart = false,
                        isEnd = true,
                        colors = colors,
                        heightDp = segH,
                        onClick = { showMoreMenu = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (showMoreMenu) {
                        DropdownMenu(expanded = true, onDismissRequest = { showMoreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Найти текст") },
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                onClick = { onOpenSearch(); showMoreMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Перевести (Gemini)") },
                                leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null) },
                                onClick = { onTranslate(); showMoreMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("Эквалайзер") },
                                leadingIcon = { Icon(Icons.Rounded.GraphicEq, null) },
                                onClick = { onOpenEqualizer(); showMoreMenu = false }
                            )
                            DropdownMenuItem(
                                text = { Text("На весь экран (F)") },
                                leadingIcon = { Icon(Icons.Rounded.OpenInFull, null) },
                                onClick = { onFullscreen(); showMoreMenu = false }
                            )
                        }
                    }
                }
            }

            if (showVolumeRow) {
                Spacer(Modifier.height(if (compact) 4.dp else 10.dp))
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
                            tint = colors.content.copy(alpha = 0.82f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    SleekVolumeSlider(
                        value = if (settings.muted) 0f else settings.volume,
                        onValueChange = onVolumeChange,
                        activeColor = colors.accent,
                        inactiveColor = colors.content.copy(alpha = 0.22f),
                        modifier = Modifier.weight(1f).height(if (compact) 24.dp else 28.dp)
                    )
                }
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
    val posState = positionMsFlow.collectAsState()
    val currentSecond by remember(positionMsFlow) { derivedStateOf { posState.value / 1000L } }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            formatDurationMs(currentSecond * 1000L),
            style = MaterialTheme.typography.labelSmall,
            color = colors.content.copy(alpha = 0.80f)
        )
        if (!badge.isNullOrBlank()) {
            Surface(shape = CircleShape, color = colors.pillContainer) {
                Text(
                    badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.content.copy(alpha = 0.90f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }
        Text(
            formatDurationMs(durationMs),
            style = MaterialTheme.typography.labelSmall,
            color = colors.content.copy(alpha = 0.80f)
        )
    }
}

@Composable
private fun SleekVolumeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    activeColor: Color,
    inactiveColor: Color,
    modifier: Modifier = Modifier
) {
    val clamped = value.coerceIn(0f, 1f)
    Canvas(
        modifier = modifier
            .pointerHoverIcon(PointerIcon.Hand)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    onValueChange((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onValueChange((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                }
            }
    ) {
        val midY = size.height / 2f
        val thumbR = 6.dp.toPx()
        val strokeW = 3.5.dp.toPx()
        val usableW = (size.width - thumbR * 2f).coerceAtLeast(1f)
        val thumbX = thumbR + clamped * usableW
        drawLine(
            color = inactiveColor,
            start = Offset(thumbR, midY),
            end = Offset(size.width - thumbR, midY),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        if (thumbX > thumbR) {
            drawLine(
                color = activeColor,
                start = Offset(thumbR, midY),
                end = Offset(thumbX, midY),
                strokeWidth = strokeW,
                cap = StrokeCap.Round
            )
        }
        drawCircle(color = activeColor, radius = thumbR, center = Offset(thumbX, midY))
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
    heightDp: androidx.compose.ui.unit.Dp,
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
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        if (pressed) 0.92f else 1f,
        spring(stiffness = Spring.StiffnessMedium, dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "segPressScale"
    )
    Surface(
        shape = shape,
        color = if (active) colors.secondaryButtonContainer else colors.pillContainer,
        modifier = modifier
            .height(heightDp)
            .graphicsLayer { scaleX = pressScale; scaleY = pressScale }
            .clip(shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDesc,
                tint = if (active) colors.secondaryButtonContent else colors.content.copy(alpha = 0.92f),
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
    val listState = rememberLazyListState()
    val scrollbarStyle = defaultScrollbarStyle().copy(
        unhoverColor = colors.content.copy(alpha = 0.16f),
        hoverColor = colors.content.copy(alpha = 0.38f),
        thickness = 6.dp
    )
    Column(Modifier.fillMaxSize().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            Surface(
                shape = CircleShape,
                color = colors.pillContainer,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onBack)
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
                modifier = Modifier
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onClear)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            )
        }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 12.dp)
            ) {
                itemsIndexed(queue, key = { idx, t -> "${idx}_${t.id}" }) { idx, track ->
                    val isCurrent = idx == currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isCurrent) colors.accent.copy(alpha = 0.22f) else colors.pillContainer.copy(alpha = 0.45f))
                            .pointerHoverIcon(PointerIcon.Hand)
                            .clickable { onPlayIndex(idx) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ArtworkImage(track.artPath, track.title, shape = RoundedCornerShape(8.dp), iconSize = 14.dp, decodeSizePx = 96, modifier = Modifier.size(38.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.bodySmall, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium, color = if (isCurrent) colors.accent else colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.labelSmall, color = colors.content.copy(alpha = 0.68f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onRemoveIndex(idx) }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, "Убрать", tint = colors.content.copy(alpha = 0.68f), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
            VerticalScrollbar(
                adapter = rememberScrollbarAdapter(listState),
                style = scrollbarStyle,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
            )
        }
    }
}

/**
 * Full-window immersive split cinema mode (`F`): left side shows the authentic mobile Player card,
 * right side shows giant word-synced lyrics on the same seamless album-colored HCT canvas.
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
    onSetAlignment: (String) -> Unit = {},
    onOpenEqualizer: () -> Unit = {},
    onAdjustOffset: (Int) -> Unit,
    onResetLyrics: () -> Unit
) {
    // ONE single uniform opaque surface; underlying workspace is already omitted while fullscreen is open,
    // and clickable(indication = null) absorbs stray background taps without intercepting child buttons.
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.container)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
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
                onOpenSearch = onOpenSearch,
                onTranslate = { onTranslate(lyrics?.hasTranslation == true) },
                onOpenEqualizer = { onClose(); onOpenEqualizer() },
                onFullscreen = onClose,
                isFullscreenMode = true,
                modifier = Modifier.weight(0.42f).fillMaxHeight()
            )
            DesktopLyricsPane(
                track = track,
                lyrics = lyrics,
                romanizations = romanizations,
                positionMsFlow = positionMsFlow,
                durationMs = durationMs,
                isPlaying = isPlaying,
                settings = settings,
                colors = colors,
                isLoadingLyrics = isLoadingLyrics,
                isTranslating = isTranslating,
                isFullscreen = true,
                onPlayPause = onPlayPause,
                onSeekTo = onSeekTo,
                onOpenSearch = onOpenSearch,
                onTranslate = onTranslate,
                onDeleteTranslation = onDeleteTranslation,
                onToggleTranslation = onToggleTranslation,
                onToggleRomanization = onToggleRomanization,
                onSetAlignment = onSetAlignment,
                onAdjustOffset = onAdjustOffset,
                onResetLyrics = onResetLyrics,
                onBackClick = onClose,
                modifier = Modifier.weight(0.58f).fillMaxHeight()
            )
        }
    }
}

private fun Modifier.fadingRightEdge(edgeWidth: androidx.compose.ui.unit.Dp): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val edgePx = edgeWidth.toPx().coerceAtMost(size.width * 0.25f)
            if (edgePx > 0f && size.width > 0f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Black, Color.Transparent),
                        startX = size.width - edgePx,
                        endX = size.width
                    ),
                    blendMode = BlendMode.DstIn
                )
            }
        }
