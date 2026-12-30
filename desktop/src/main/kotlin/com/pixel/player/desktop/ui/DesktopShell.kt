package com.pixel.player.desktop.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixel.player.desktop.data.DesktopSettings
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.ThemeMode
import com.pixel.player.desktop.lyrics.LyricsSearchCandidate
import com.pixel.player.desktop.state.DesktopDestination
import com.pixel.player.desktop.state.DesktopPlayerController
import com.pixel.player.desktop.state.DesktopUiState
import com.pixel.player.desktop.state.LibraryTab
import com.pixel.player.desktop.state.RightPaneTab
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.lyrics.FetchLyricsDesktopDialog
import com.pixel.player.desktop.ui.player.DesktopNowPlayingCard
import com.pixel.player.desktop.ui.player.FullscreenPlayerLyricsOverlay
import com.pixel.player.desktop.ui.screens.EqualizerScreen
import com.pixel.player.desktop.ui.screens.HomeScreen
import com.pixel.player.desktop.ui.screens.LibraryScreen
import com.pixel.player.desktop.ui.screens.SearchScreen
import com.pixel.player.desktop.ui.screens.SettingsScreen
import com.pixel.player.desktop.ui.screens.StatsScreen
import com.pixel.player.desktop.ui.screens.SyncScreen
import com.pixel.player.desktop.ui.theme.AlbumPlayerColors
import com.pixel.player.desktop.ui.theme.PixelDesktopTheme
import com.pixel.player.desktop.ui.theme.rememberAlbumPlayerColors
import kotlinx.coroutines.flow.StateFlow

private val ImmersiveEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun DesktopApp(
    controller: DesktopPlayerController,
    appIcon: ImageBitmap?
) {
    val state by controller.uiState.collectAsState()
    val isPlaying by controller.isPlayingFlow.collectAsState()
    val durationMs by controller.durationMsFlow.collectAsState()

    DesktopAppContent(
        state = state,
        positionMsFlow = controller.positionMsFlow,
        isPlaying = isPlaying,
        durationMs = durationMs,
        appIcon = appIcon,
        onClearToast = controller::clearToast,
        onSelectDestination = controller::setDestination,
        onSelectLibraryTab = controller::setLibraryTab,
        onOpenAlbum = controller::openAlbum,
        onOpenArtist = controller::openArtist,
        onClearLibraryDetail = controller::clearLibraryDetail,
        onSearchQueryChange = controller::setSearchQuery,
        onRescan = controller::rescanLibrary,
        onToggleTheme = {
            val next = when (state.settings.themeMode) {
                ThemeMode.DARK -> ThemeMode.AMOLED
                ThemeMode.AMOLED -> ThemeMode.LIGHT
                ThemeMode.LIGHT -> ThemeMode.DARK
            }
            controller.setThemeMode(next)
        },
        onToggleRightPane = { controller.toggleRightPane(RightPaneTab.PLAYER) },
        onSelectRightPaneTab = controller::setRightPaneTab,
        onPlayTrack = { t, q -> controller.playTrack(t, q) },
        onPlayQueue = { q, shuf ->
            controller.updateSettings { copy(shuffleEnabled = shuf) }
            q.firstOrNull()?.let { controller.playTrack(it, q) }
        },
        onToggleFavorite = controller::toggleFavorite,
        onAddToQueue = controller::addToQueue,
        onPlayNext = controller::playNextInQueue,
        onAddToPlaylist = controller::addTrackToPlaylist,
        onCreatePlaylist = controller::createPlaylist,
        onDeletePlaylist = controller::deletePlaylist,
        onRemoveFromPlaylist = controller::removeTrackFromPlaylist,
        onEqualizerChange = controller::setEqualizer,
        onUpdateSettings = controller::updateSettings,
        onAddMusicFolder = controller::addMusicFolder,
        onRemoveMusicFolder = controller::removeMusicFolder,
        onPlayPause = controller::togglePlayPause,
        onPrev = controller::playPrevious,
        onNext = controller::playNext,
        onSeekTo = controller::seekTo,
        onToggleShuffle = controller::toggleShuffle,
        onCycleRepeat = controller::cycleRepeatMode,
        onVolumeChange = controller::setVolume,
        onToggleMute = controller::toggleMute,
        onOpenLyricsSearch = controller::openLyricsSearchDialog,
        onSearchLyricsOnline = controller::searchLyricsOnline,
        onPickLyricsCandidate = controller::pickLyricsCandidate,
        onDismissLyricsSearch = controller::dismissLyricsSearchDialog,
        onTranslateLyrics = controller::translateCurrentLyrics,
        onDeleteTranslation = controller::deleteCurrentTranslation,
        onAdjustLyricsOffset = controller::adjustLyricsOffset,
        onResetLyrics = controller::resetCurrentLyrics,
        onPlayQueueIndex = controller::playFromQueueIndex,
        onRemoveQueueIndex = controller::removeFromQueue,
        onClearQueue = controller::clearQueue,
        onSetFullscreenLyrics = controller::setFullscreenLyrics
    )
}

/**
 * Stateless root UI composable shared between live production app and headless
 * `ImageComposeScene` screenshot/recomposition verification tests.
 */
@Composable
fun DesktopAppContent(
    state: DesktopUiState,
    positionMsFlow: StateFlow<Long>,
    isPlaying: Boolean,
    durationMs: Long,
    appIcon: ImageBitmap?,
    onClearToast: () -> Unit = {},
    onSelectDestination: (DesktopDestination) -> Unit = {},
    onSelectLibraryTab: (LibraryTab) -> Unit = {},
    onOpenAlbum: (String) -> Unit = {},
    onOpenArtist: (String) -> Unit = {},
    onClearLibraryDetail: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit = {},
    onRescan: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onToggleRightPane: () -> Unit = {},
    onSelectRightPaneTab: (RightPaneTab) -> Unit = {},
    onPlayTrack: (DesktopTrack, List<DesktopTrack>) -> Unit = { _, _ -> },
    onPlayQueue: (List<DesktopTrack>, Boolean) -> Unit = { _, _ -> },
    onToggleFavorite: (DesktopTrack) -> Unit = {},
    onAddToQueue: (DesktopTrack) -> Unit = {},
    onPlayNext: (DesktopTrack) -> Unit = {},
    onAddToPlaylist: (String, String) -> Unit = { _, _ -> },
    onCreatePlaylist: (String) -> Unit = {},
    onDeletePlaylist: (String) -> Unit = {},
    onRemoveFromPlaylist: (String, Int) -> Unit = { _, _ -> },
    onEqualizerChange: (com.pixel.player.desktop.data.EqualizerState) -> Unit = {},
    onUpdateSettings: (DesktopSettings.() -> DesktopSettings) -> Unit = {},
    onAddMusicFolder: (String) -> Unit = {},
    onRemoveMusicFolder: (String) -> Unit = {},
    onPlayPause: () -> Unit = {},
    onPrev: () -> Unit = {},
    onNext: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onVolumeChange: (Float) -> Unit = {},
    onToggleMute: () -> Unit = {},
    onOpenLyricsSearch: () -> Unit = {},
    onSearchLyricsOnline: (String, String?) -> Unit = { _, _ -> },
    onPickLyricsCandidate: (LyricsSearchCandidate) -> Unit = {},
    onDismissLyricsSearch: () -> Unit = {},
    onTranslateLyrics: (Boolean) -> Unit = {},
    onDeleteTranslation: () -> Unit = {},
    onAdjustLyricsOffset: (Int) -> Unit = {},
    onResetLyrics: () -> Unit = {},
    onPlayQueueIndex: (Int) -> Unit = {},
    onRemoveQueueIndex: (Int) -> Unit = {},
    onClearQueue: () -> Unit = {},
    onSetFullscreenLyrics: (Boolean) -> Unit = {}
) {
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        onClearToast()
    }

    PixelDesktopTheme(themeMode = state.settings.themeMode) {
        val albumColors = rememberAlbumPlayerColors(
            artPath = state.currentTrack?.artPath,
            dynamicEnabled = state.settings.dynamicPalette,
            themeMode = state.settings.themeMode
        )

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showRightCard = state.rightPaneOpen && maxWidth >= 1040.dp
                val compactTopBar = maxWidth < 960.dp
                val contentBottomInset = if (showRightCard) 20.dp else 96.dp
                val rightCardWidth = if (maxWidth >= 1480.dp) 412.dp else 384.dp

                // Keep underlying workspace alive only while fading in/out fullscreen so transitions
                // never flash dark or cold-recompose; pause background clocks immediately!
                val fullscreenTransition = updateTransition(state.isFullscreenLyrics, label = "fullscreenLyrics")
                val fullyOpaqueFullscreen = fullscreenTransition.currentState && fullscreenTransition.targetState
                val backgroundIsPlaying = isPlaying && !state.isFullscreenLyrics
                if (!fullyOpaqueFullscreen) {
                Row(modifier = Modifier.fillMaxSize()) {
                    // Clean 7-item scrollable Navigation Rail (never clips at 560dp height!)
                    DesktopNavRail(
                        selected = state.destination,
                        appIcon = appIcon,
                        onSelect = onSelectDestination
                    )

                    // Center workspace (borderless `#141318`)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            MobileStyleTopBar(
                                appIcon = appIcon,
                                showBrandText = !compactTopBar,
                                isScanning = state.isScanning,
                                scanStatus = state.scanProgress?.let { "${it.current}/${it.total}" },
                                themeMode = state.settings.themeMode,
                                showPlayerToggle = !showRightCard,
                                onOpenSearch = { onSelectDestination(DesktopDestination.SEARCH) },
                                onOpenSettings = { onSelectDestination(DesktopDestination.SETTINGS) },
                                onTogglePlayerCard = onToggleRightPane,
                                onRescan = onRescan,
                                onToggleTheme = onToggleTheme
                            )

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                AnimatedContent(
                                    targetState = state.destination,
                                    transitionSpec = {
                                        (fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                                            slideInVertically(tween(220, easing = FastOutSlowInEasing)) { it / 32 })
                                            .togetherWith(fadeOut(tween(130)))
                                    },
                                    label = "destinationTransition"
                                ) { destination ->
                                when (destination) {
                                    DesktopDestination.HOME -> HomeScreen(
                                        tracks = state.tracks,
                                        albums = state.albums,
                                        recentHistory = state.recentHistory,
                                        currentTrackId = state.currentTrack?.id,
                                        playlists = state.playlists,
                                        bottomInset = contentBottomInset,
                                        onPlayTrack = onPlayTrack,
                                        onPlayQueue = onPlayQueue,
                                        onOpenAlbum = onOpenAlbum,
                                        onToggleFavorite = onToggleFavorite,
                                        onAddToQueue = onAddToQueue,
                                        onPlayNext = onPlayNext,
                                        onAddToPlaylist = onAddToPlaylist
                                    )
                                    DesktopDestination.LIBRARY -> LibraryScreen(
                                        tab = state.libraryTab,
                                        selectedAlbumKey = state.selectedAlbumKey,
                                        selectedArtistName = state.selectedArtistName,
                                        tracks = state.tracks,
                                        albums = state.albums,
                                        artists = state.artists,
                                        playlists = state.playlists,
                                        currentTrackId = state.currentTrack?.id,
                                        bottomInset = contentBottomInset,
                                        onSelectTab = onSelectLibraryTab,
                                        onOpenAlbum = onOpenAlbum,
                                        onOpenArtist = onOpenArtist,
                                        onBackFromDetail = onClearLibraryDetail,
                                        onPlayTrack = onPlayTrack,
                                        onPlayQueue = onPlayQueue,
                                        onToggleFavorite = onToggleFavorite,
                                        onAddToQueue = onAddToQueue,
                                        onPlayNext = onPlayNext,
                                        onAddToPlaylist = onAddToPlaylist,
                                        onCreatePlaylist = onCreatePlaylist,
                                        onDeletePlaylist = onDeletePlaylist,
                                        onRemoveFromPlaylist = onRemoveFromPlaylist
                                    )
                                    DesktopDestination.SEARCH -> SearchScreen(
                                        query = state.searchQuery,
                                        tracks = state.tracks,
                                        albums = state.albums,
                                        artists = state.artists,
                                        playlists = state.playlists,
                                        currentTrackId = state.currentTrack?.id,
                                        bottomInset = contentBottomInset,
                                        onQueryChange = onSearchQueryChange,
                                        onOpenAlbum = onOpenAlbum,
                                        onOpenArtist = onOpenArtist,
                                        onPlayTrack = onPlayTrack,
                                        onToggleFavorite = onToggleFavorite,
                                        onAddToQueue = onAddToQueue,
                                        onPlayNext = onPlayNext,
                                        onAddToPlaylist = onAddToPlaylist
                                    )
                                    DesktopDestination.STATS -> StatsScreen(
                                        tracks = state.tracks,
                                        history = state.recentHistory,
                                        bottomInset = contentBottomInset
                                    )
                                    DesktopDestination.EQUALIZER -> EqualizerScreen(
                                        state = state.settings.equalizer,
                                        mpvAvailable = state.mpvAvailable,
                                        bottomInset = contentBottomInset,
                                        onChange = onEqualizerChange
                                    )
                                    DesktopDestination.SYNC -> SyncScreen(
                                        deviceName = state.settings.syncDeviceName,
                                        trackCount = state.tracks.size,
                                        playlistCount = state.playlists.size,
                                        allowRemoteDeletes = state.settings.syncAllowRemoteDeletes,
                                        bottomInset = contentBottomInset,
                                        onToggleAllowDeletes = { onUpdateSettings { copy(syncAllowRemoteDeletes = it) } },
                                        onDeviceNameChange = { onUpdateSettings { copy(syncDeviceName = it) } }
                                    )
                                    DesktopDestination.SETTINGS -> SettingsScreen(
                                        settings = state.settings,
                                        mpvAvailable = state.mpvAvailable,
                                        mprisRegistered = state.mprisRegistered,
                                        bottomInset = contentBottomInset,
                                        onAddFolder = onAddMusicFolder,
                                        onRemoveFolder = onRemoveMusicFolder,
                                        onUpdateSettings = onUpdateSettings
                                    )
                                }
                                }
                            }
                        }

                        // Floating Mini-Player Pill (matching alpha40_library.png) when right card is hidden
                        if (!showRightCard) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .height(104.dp)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.background.copy(alpha = 0.92f)
                                            )
                                        )
                                    )
                            )
                            FloatingMiniPlayerPill(
                                track = state.currentTrack,
                                positionMsFlow = positionMsFlow,
                                durationMs = durationMs,
                                isPlaying = backgroundIsPlaying,
                                colors = albumColors,
                                onPlayPause = onPlayPause,
                                onPrev = onPrev,
                                onNext = onNext,
                                onOpenLyrics = { onSetFullscreenLyrics(true) },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .widthIn(max = 760.dp)
                            )
                        }
                    }

                    // Floating Mobile-Authentic Right Player / Lyrics / Queue Card (`RoundedCornerShape(32.dp)`)
                    if (showRightCard) {
                        DesktopNowPlayingCard(
                            tab = state.rightPaneTab,
                            track = state.currentTrack,
                            lyrics = state.currentLyrics,
                            romanizations = state.currentRomanizations,
                            queue = state.queue,
                            queueIndex = state.queueIndex,
                            positionMsFlow = positionMsFlow,
                            durationMs = durationMs,
                            isPlaying = backgroundIsPlaying,
                            settings = state.settings,
                            colors = albumColors,
                            isLoadingLyrics = state.isLoadingLyrics,
                            isTranslating = state.isTranslatingLyrics,
                            onSelectTab = onSelectRightPaneTab,
                            onPlayPause = onPlayPause,
                            onPrev = onPrev,
                            onNext = onNext,
                            onSeekTo = onSeekTo,
                            onToggleShuffle = onToggleShuffle,
                            onCycleRepeat = onCycleRepeat,
                            onToggleFavorite = { state.currentTrack?.let(onToggleFavorite) },
                            onVolumeChange = onVolumeChange,
                            onToggleMute = onToggleMute,
                            onOpenSearch = onOpenLyricsSearch,
                            onTranslate = onTranslateLyrics,
                            onDeleteTranslation = onDeleteTranslation,
                            onToggleTranslation = { onUpdateSettings { copy(showTranslation = !showTranslation) } },
                            onToggleRomanization = { onUpdateSettings { copy(showRomanization = !showRomanization) } },
                            onSetAlignment = { align -> onUpdateSettings { copy(lyricsAlignment = align) } },
                            onOpenEqualizer = { onSelectDestination(DesktopDestination.EQUALIZER) },
                            onAdjustOffset = onAdjustLyricsOffset,
                            onResetLyrics = onResetLyrics,
                            onPlayQueueIndex = onPlayQueueIndex,
                            onRemoveQueueIndex = onRemoveQueueIndex,
                            onClearQueue = onClearQueue,
                            onFullscreen = { onSetFullscreenLyrics(true) },
                            modifier = Modifier
                                .width(rightCardWidth)
                                .fillMaxHeight()
                                .padding(top = 12.dp, bottom = 12.dp, end = 12.dp)
                        )
                    }
                }
                }

                // Seamless full-window Player + Lyrics overlay (`F`)
                fullscreenTransition.AnimatedVisibility(
                    visible = { it },
                    enter = fadeIn(tween(280, easing = ImmersiveEase)) +
                        scaleIn(tween(300, easing = ImmersiveEase), initialScale = 0.965f),
                    exit = fadeOut(tween(220, easing = ImmersiveEase)) +
                        scaleOut(tween(220, easing = ImmersiveEase), targetScale = 0.975f)
                ) {
                    FullscreenPlayerLyricsOverlay(
                        track = state.currentTrack,
                        lyrics = state.currentLyrics,
                        romanizations = state.currentRomanizations,
                        positionMsFlow = positionMsFlow,
                        durationMs = durationMs,
                        isPlaying = isPlaying,
                        settings = state.settings,
                        colors = albumColors,
                        isLoadingLyrics = state.isLoadingLyrics,
                        isTranslating = state.isTranslatingLyrics,
                        onClose = { onSetFullscreenLyrics(false) },
                        onPlayPause = onPlayPause,
                        onPrev = onPrev,
                        onNext = onNext,
                        onSeekTo = onSeekTo,
                        onToggleShuffle = onToggleShuffle,
                        onCycleRepeat = onCycleRepeat,
                        onToggleFavorite = { state.currentTrack?.let(onToggleFavorite) },
                        onVolumeChange = onVolumeChange,
                        onToggleMute = onToggleMute,
                        onOpenSearch = onOpenLyricsSearch,
                        onTranslate = onTranslateLyrics,
                        onDeleteTranslation = onDeleteTranslation,
                        onToggleTranslation = { onUpdateSettings { copy(showTranslation = !showTranslation) } },
                        onToggleRomanization = { onUpdateSettings { copy(showRomanization = !showRomanization) } },
                        onSetAlignment = { align -> onUpdateSettings { copy(lyricsAlignment = align) } },
                        onOpenEqualizer = { onSelectDestination(DesktopDestination.EQUALIZER) },
                        onAdjustOffset = onAdjustLyricsOffset,
                        onResetLyrics = onResetLyrics
                    )
                }

                val activeTrack = state.currentTrack
                if (state.showFetchLyricsDialog && activeTrack != null) {
                    FetchLyricsDesktopDialog(
                        track = activeTrack,
                        isSearching = state.isSearchingLyrics,
                        results = state.lyricsSearchResults,
                        error = state.lyricsSearchError,
                        onSearch = onSearchLyricsOnline,
                        onPick = onPickLyricsCandidate,
                        onDismiss = onDismissLyricsSearch
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = if (showRightCard) 24.dp else 94.dp)
                )
            }
        }
    }
}

private data class NavItem(val dest: DesktopDestination, val label: String, val icon: ImageVector)

@Composable
private fun DesktopNavRail(
    selected: DesktopDestination,
    appIcon: ImageBitmap?,
    onSelect: (DesktopDestination) -> Unit
) {
    val items = remember {
        listOf(
            NavItem(DesktopDestination.HOME, "Главная", Icons.Rounded.Home),
            NavItem(DesktopDestination.LIBRARY, "Медиа", Icons.Rounded.LibraryMusic),
            NavItem(DesktopDestination.SEARCH, "Поиск", Icons.Rounded.Search),
            NavItem(DesktopDestination.STATS, "Статы", Icons.Rounded.BarChart),
            NavItem(DesktopDestination.EQUALIZER, "EQ", Icons.Rounded.GraphicEq),
            NavItem(DesktopDestination.SYNC, "Синк", Icons.Rounded.Sync),
            NavItem(DesktopDestination.SETTINGS, "Опции", Icons.Rounded.Settings)
        )
    }
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.width(80.dp),
        header = {
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = "PixelPlayer Extended",
                    modifier = Modifier
                        .padding(top = 12.dp, bottom = 10.dp)
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { item ->
                NavigationRailItem(
                    selected = selected == item.dest,
                    onClick = { onSelect(item.dest) },
                    icon = { Icon(item.icon, item.label, modifier = Modifier.size(20.dp)) },
                    label = {
                        Text(
                            item.label,
                            maxLines = 1,
                            style = MaterialTheme.typography.labelSmall,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationRailItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.onBackground,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.pointerHoverIcon(PointerIcon.Hand)
                )
            }
        }
    }
}

@Composable
private fun MobileStyleTopBar(
    appIcon: ImageBitmap?,
    showBrandText: Boolean,
    isScanning: Boolean,
    scanStatus: String?,
    themeMode: ThemeMode,
    showPlayerToggle: Boolean,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onTogglePlayerCard: () -> Unit,
    onRescan: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Mobile-authentic brand pill chip (`alpha40_home.png`)
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier.padding(
                    start = 8.dp,
                    end = if (showBrandText) 16.dp else 8.dp,
                    top = 7.dp,
                    bottom = 7.dp
                ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp).clip(RoundedCornerShape(7.dp))
                    )
                }
                if (showBrandText) {
                    Text(
                        "PixelPlayer Extended",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))

        // Clean mobile circular icon cluster (`alpha40_home.png`)
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onOpenSearch)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Search, "Поиск (Ctrl+K)", modifier = Modifier.size(20.dp))
            }
        }

        if (isScanning) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    scanStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
                }
            }
        } else {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onRescan)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Refresh, "Пересканировать медиатеку", modifier = Modifier.size(20.dp))
                }
            }
        }

        if (showPlayerToggle) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onTogglePlayerCard)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Lyrics, "Открыть плеер / текст", modifier = Modifier.size(20.dp))
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onToggleTheme)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    when (themeMode) {
                        ThemeMode.LIGHT -> Icons.Rounded.DarkMode
                        else -> Icons.Rounded.LightMode
                    },
                    "Сменить тему",
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onOpenSettings)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Settings, "Настройки", modifier = Modifier.size(20.dp))
            }
        }
    }
}

/**
 * Floating mobile-authentic Mini-Player pill matching `alpha40_library.png`:
 * circular progress ring drawn around the album cover in `Canvas` draw phase (0 recompositions!).
 */
@Composable
private fun FloatingMiniPlayerPill(
    track: DesktopTrack?,
    positionMsFlow: StateFlow<Long>,
    durationMs: Long,
    isPlaying: Boolean,
    colors: AlbumPlayerColors,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val positionState = positionMsFlow.collectAsState()
    val safeDur = (durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L).coerceAtLeast(1L)
    val playRadius by animateDpAsState(
        targetValue = if (isPlaying) 14.dp else 22.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = Spring.DampingRatioLowBouncy)
    )

    Surface(
        modifier = modifier.fillMaxWidth().height(72.dp),
        shape = RoundedCornerShape(26.dp),
        color = colors.container,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .pointerHoverIcon(PointerIcon.Hand)
                .clickable(onClick = onOpenLyrics)
                .padding(start = 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Album art with circular progress ring (reads positionState.value strictly inside Canvas!)
            Box(modifier = Modifier.size(50.dp), contentAlignment = Alignment.Center) {
                ArtworkImage(
                    artPath = track?.artPath,
                    contentDescription = track?.title,
                    shape = CircleShape,
                    decodeSizePx = 112,
                    iconSize = 20.dp,
                    modifier = Modifier.size(40.dp)
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 3.dp.toPx()
                    val progress = (positionState.value.toFloat() / safeDur).coerceIn(0f, 1f)
                    drawCircle(
                        color = colors.content.copy(alpha = 0.20f),
                        style = Stroke(width = stroke)
                    )
                    if (progress > 0f) {
                        drawArc(
                            color = colors.accent,
                            startAngle = -90f,
                            sweepAngle = progress * 360f,
                            useCenter = false,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                }
            }

            Column(Modifier.weight(1f)) {
                Text(
                    track?.title ?: "Ничего не играет",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    track?.artist ?: "Выберите трек",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.content.copy(alpha = 0.74f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onPrev) { Icon(Icons.Rounded.SkipPrevious, "Назад", tint = colors.content) }
            Surface(
                shape = RoundedCornerShape(playRadius),
                color = colors.playPauseContainer,
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(playRadius))
                    .pointerHoverIcon(PointerIcon.Hand)
                    .clickable(onClick = onPlayPause)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        "Воспроизведение",
                        tint = colors.playPauseContent
                    )
                }
            }
            IconButton(onClick = onNext) { Icon(Icons.Rounded.SkipNext, "Далее", tint = colors.content) }
            IconButton(onClick = onOpenLyrics) { Icon(Icons.Rounded.OpenInFull, "На весь экран (F)", tint = colors.content, modifier = Modifier.size(20.dp)) }
        }
    }
}
