package com.pixel.player.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.ThemeMode
import com.pixel.player.desktop.state.DesktopDestination
import com.pixel.player.desktop.state.DesktopPlayerController
import com.pixel.player.desktop.state.RightPaneTab
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.components.WavySeekBar
import com.pixel.player.desktop.ui.lyrics.FetchLyricsDesktopDialog
import com.pixel.player.desktop.ui.player.DesktopNowPlayingCard
import com.pixel.player.desktop.ui.player.FullscreenPlayerLyricsOverlay
import com.pixel.player.desktop.ui.screens.AlbumsScreen
import com.pixel.player.desktop.ui.screens.ArtistsScreen
import com.pixel.player.desktop.ui.screens.EqualizerScreen
import com.pixel.player.desktop.ui.screens.HomeScreen
import com.pixel.player.desktop.ui.screens.PlaylistsScreen
import com.pixel.player.desktop.ui.screens.SettingsScreen
import com.pixel.player.desktop.ui.screens.StatsScreen
import com.pixel.player.desktop.ui.screens.SyncScreen
import com.pixel.player.desktop.ui.screens.TracksScreen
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
    // ONLY subscribe to low-frequency playback booleans/duration here — NEVER positionMsFlow!
    val isPlaying by controller.isPlayingFlow.collectAsState()
    val durationMs by controller.durationMsFlow.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        controller.clearToast()
    }

    val filteredTracks = remember(state.tracks, state.searchQuery) {
        val q = state.searchQuery.trim()
        if (q.isEmpty()) state.tracks
        else state.tracks.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true)
        }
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
                val showRightCard = state.rightPaneOpen && maxWidth >= 1020.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    // Soft borderless pill Navigation Rail
                    DesktopNavRail(
                        selected = state.destination,
                        appIcon = appIcon,
                        onSelect = controller::setDestination
                    )

                    // Center library workspace (borderless `#141318`)
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            MobileStyleTopBar(
                                appIcon = appIcon,
                                query = state.searchQuery,
                                onQueryChange = controller::setSearchQuery,
                                isScanning = state.isScanning,
                                scanStatus = state.scanProgress?.let { "${it.current}/${it.total}" },
                                themeMode = state.settings.themeMode,
                                showPlayerToggle = !showRightCard,
                                onTogglePlayerCard = { controller.toggleRightPane(RightPaneTab.PLAYER) },
                                onRescan = controller::rescanLibrary,
                                onToggleTheme = {
                                    val next = when (state.settings.themeMode) {
                                        ThemeMode.DARK -> ThemeMode.AMOLED
                                        ThemeMode.AMOLED -> ThemeMode.LIGHT
                                        ThemeMode.LIGHT -> ThemeMode.DARK
                                    }
                                    controller.setThemeMode(next)
                                }
                            )

                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                when (state.destination) {
                                    DesktopDestination.HOME -> HomeScreen(
                                        tracks = filteredTracks,
                                        albums = state.albums,
                                        recentHistory = state.recentHistory,
                                        currentTrackId = state.currentTrack?.id,
                                        playlists = state.playlists,
                                        onPlayTrack = { t, q -> controller.playTrack(t, q) },
                                        onPlayQueue = { q, shuf ->
                                            controller.updateSettings { copy(shuffleEnabled = shuf) }
                                            q.firstOrNull()?.let { controller.playTrack(it, q) }
                                        },
                                        onToggleFavorite = controller::toggleFavorite,
                                        onAddToQueue = controller::addToQueue,
                                        onPlayNext = controller::playNextInQueue,
                                        onAddToPlaylist = controller::addTrackToPlaylist
                                    )
                                    DesktopDestination.TRACKS -> TracksScreen(
                                        title = "Все треки",
                                        tracks = filteredTracks,
                                        currentTrackId = state.currentTrack?.id,
                                        playlists = state.playlists,
                                        onPlayTrack = { t, q -> controller.playTrack(t, q) },
                                        onToggleFavorite = controller::toggleFavorite,
                                        onAddToQueue = controller::addToQueue,
                                        onPlayNext = controller::playNextInQueue,
                                        onAddToPlaylist = controller::addTrackToPlaylist
                                    )
                                    DesktopDestination.ALBUMS -> AlbumsScreen(
                                        albums = state.albums,
                                        tracks = state.tracks,
                                        onPlayAlbum = { list -> list.firstOrNull()?.let { controller.playTrack(it, list) } }
                                    )
                                    DesktopDestination.ARTISTS -> ArtistsScreen(
                                        artists = state.artists,
                                        tracks = state.tracks,
                                        onPlayArtist = { list -> list.firstOrNull()?.let { controller.playTrack(it, list) } }
                                    )
                                    DesktopDestination.PLAYLISTS -> PlaylistsScreen(
                                        playlists = state.playlists,
                                        tracks = state.tracks,
                                        onCreatePlaylist = controller::createPlaylist,
                                        onDeletePlaylist = controller::deletePlaylist,
                                        onPlayTrack = { t, q -> controller.playTrack(t, q) },
                                        onRemoveFromPlaylist = controller::removeTrackFromPlaylist
                                    )
                                    DesktopDestination.FAVORITES -> TracksScreen(
                                        title = "Избранное",
                                        tracks = filteredTracks.filter { it.isFavorite },
                                        currentTrackId = state.currentTrack?.id,
                                        playlists = state.playlists,
                                        onPlayTrack = { t, q -> controller.playTrack(t, q) },
                                        onToggleFavorite = controller::toggleFavorite,
                                        onAddToQueue = controller::addToQueue,
                                        onPlayNext = controller::playNextInQueue,
                                        onAddToPlaylist = controller::addTrackToPlaylist
                                    )
                                    DesktopDestination.STATS -> StatsScreen(
                                        tracks = state.tracks,
                                        history = state.recentHistory
                                    )
                                    DesktopDestination.EQUALIZER -> EqualizerScreen(
                                        state = state.settings.equalizer,
                                        mpvAvailable = state.mpvAvailable,
                                        onChange = controller::setEqualizer
                                    )
                                    DesktopDestination.SYNC -> SyncScreen(
                                        deviceName = state.settings.syncDeviceName,
                                        trackCount = state.tracks.size,
                                        playlistCount = state.playlists.size,
                                        allowRemoteDeletes = state.settings.syncAllowRemoteDeletes,
                                        onToggleAllowDeletes = { controller.updateSettings { copy(syncAllowRemoteDeletes = it) } },
                                        onDeviceNameChange = { controller.updateSettings { copy(syncDeviceName = it) } }
                                    )
                                    DesktopDestination.SETTINGS -> SettingsScreen(
                                        settings = state.settings,
                                        mpvAvailable = state.mpvAvailable,
                                        mprisRegistered = state.mprisRegistered,
                                        onAddFolder = controller::addMusicFolder,
                                        onRemoveFolder = controller::removeMusicFolder,
                                        onUpdateSettings = controller::updateSettings
                                    )
                                }
                            }
                        }

                        // Floating Mini-Player Pill ONLY when the right Player Card is hidden / window is narrow
                        if (!showRightCard) {
                            FloatingMiniPlayerPill(
                                track = state.currentTrack,
                                positionMsFlow = controller.positionMsFlow,
                                durationMs = durationMs,
                                isPlaying = isPlaying,
                                colors = albumColors,
                                onPlayPause = controller::togglePlayPause,
                                onPrev = controller::playPrevious,
                                onNext = controller::playNext,
                                onSeekTo = controller::seekTo,
                                onOpenLyrics = { controller.setFullscreenLyrics(true) },
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 20.dp, vertical = 14.dp)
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
                            positionMsFlow = controller.positionMsFlow,
                            durationMs = durationMs,
                            isPlaying = isPlaying,
                            settings = state.settings,
                            colors = albumColors,
                            isLoadingLyrics = state.isLoadingLyrics,
                            isTranslating = state.isTranslatingLyrics,
                            onSelectTab = controller::setRightPaneTab,
                            onPlayPause = controller::togglePlayPause,
                            onPrev = controller::playPrevious,
                            onNext = controller::playNext,
                            onSeekTo = controller::seekTo,
                            onToggleShuffle = controller::toggleShuffle,
                            onCycleRepeat = controller::cycleRepeatMode,
                            onToggleFavorite = { state.currentTrack?.let(controller::toggleFavorite) },
                            onVolumeChange = controller::setVolume,
                            onToggleMute = controller::toggleMute,
                            onOpenSearch = controller::openLyricsSearchDialog,
                            onTranslate = controller::translateCurrentLyrics,
                            onDeleteTranslation = controller::deleteCurrentTranslation,
                            onToggleTranslation = { controller.updateSettings { copy(showTranslation = !showTranslation) } },
                            onToggleRomanization = { controller.updateSettings { copy(showRomanization = !showRomanization) } },
                            onAdjustOffset = controller::adjustLyricsOffset,
                            onResetLyrics = controller::resetCurrentLyrics,
                            onPlayQueueIndex = controller::playFromQueueIndex,
                            onRemoveQueueIndex = controller::removeFromQueue,
                            onClearQueue = controller::clearQueue,
                            onFullscreen = { controller.setFullscreenLyrics(true) },
                            modifier = Modifier
                                .width(406.dp)
                                .fillMaxHeight()
                                .padding(top = 12.dp, bottom = 12.dp, end = 12.dp)
                        )
                    }
                }

                // Seamless full-window Player + Lyrics overlay (`F`)
                AnimatedVisibility(
                    visible = state.isFullscreenLyrics,
                    enter = fadeIn(tween(420, easing = ImmersiveEase)),
                    exit = fadeOut(tween(340, easing = ImmersiveEase))
                ) {
                    FullscreenPlayerLyricsOverlay(
                        track = state.currentTrack,
                        lyrics = state.currentLyrics,
                        romanizations = state.currentRomanizations,
                        positionMsFlow = controller.positionMsFlow,
                        durationMs = durationMs,
                        isPlaying = isPlaying,
                        settings = state.settings,
                        colors = albumColors,
                        isLoadingLyrics = state.isLoadingLyrics,
                        isTranslating = state.isTranslatingLyrics,
                        onClose = { controller.setFullscreenLyrics(false) },
                        onPlayPause = controller::togglePlayPause,
                        onPrev = controller::playPrevious,
                        onNext = controller::playNext,
                        onSeekTo = controller::seekTo,
                        onToggleShuffle = controller::toggleShuffle,
                        onCycleRepeat = controller::cycleRepeatMode,
                        onToggleFavorite = { state.currentTrack?.let(controller::toggleFavorite) },
                        onVolumeChange = controller::setVolume,
                        onToggleMute = controller::toggleMute,
                        onOpenSearch = controller::openLyricsSearchDialog,
                        onTranslate = controller::translateCurrentLyrics,
                        onDeleteTranslation = controller::deleteCurrentTranslation,
                        onToggleTranslation = { controller.updateSettings { copy(showTranslation = !showTranslation) } },
                        onToggleRomanization = { controller.updateSettings { copy(showRomanization = !showRomanization) } },
                        onAdjustOffset = controller::adjustLyricsOffset,
                        onResetLyrics = controller::resetCurrentLyrics
                    )
                }

                val activeTrack = state.currentTrack
                if (state.showFetchLyricsDialog && activeTrack != null) {
                    FetchLyricsDesktopDialog(
                        track = activeTrack,
                        isSearching = state.isSearchingLyrics,
                        results = state.lyricsSearchResults,
                        error = state.lyricsSearchError,
                        onSearch = controller::searchLyricsOnline,
                        onPick = controller::pickLyricsCandidate,
                        onDismiss = controller::dismissLyricsSearchDialog
                    )
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 28.dp)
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
            NavItem(DesktopDestination.TRACKS, "Треки", Icons.Rounded.MusicNote),
            NavItem(DesktopDestination.ALBUMS, "Альбомы", Icons.Rounded.Album),
            NavItem(DesktopDestination.ARTISTS, "Артисты", Icons.Rounded.Person),
            NavItem(DesktopDestination.PLAYLISTS, "Списки", Icons.AutoMirrored.Rounded.PlaylistPlay),
            NavItem(DesktopDestination.FAVORITES, "Избр.", Icons.Rounded.Favorite),
            NavItem(DesktopDestination.STATS, "Статы", Icons.Rounded.BarChart),
            NavItem(DesktopDestination.EQUALIZER, "EQ", Icons.Rounded.GraphicEq),
            NavItem(DesktopDestination.SYNC, "Синк", Icons.Rounded.Sync),
            NavItem(DesktopDestination.SETTINGS, "Опции", Icons.Rounded.Settings)
        )
    }
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.background,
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
        items.forEach { item ->
            NavigationRailItem(
                selected = selected == item.dest,
                onClick = { onSelect(item.dest) },
                icon = { Icon(item.icon, item.label, modifier = Modifier.size(20.dp)) },
                label = { Text(item.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationRailItemDefaults.colors(
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
private fun MobileStyleTopBar(
    appIcon: ImageBitmap?,
    query: String,
    onQueryChange: (String) -> Unit,
    isScanning: Boolean,
    scanStatus: String?,
    themeMode: ThemeMode,
    showPlayerToggle: Boolean,
    onTogglePlayerCard: () -> Unit,
    onRescan: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Mobile-style brand pill chip (`alpha40_home.png`)
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh
        ) {
            Row(
                modifier = Modifier.padding(start = 8.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = null,
                        modifier = Modifier.size(22.dp).clip(RoundedCornerShape(6.dp))
                    )
                }
                Text(
                    "PixelPlayer Extended",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }

        // Borderless tonal pill search field
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Поиск треков, артистов, альбомов…", maxLines = 1) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, "Очистить", modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = Color.Transparent,
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier.weight(1f).height(50.dp)
        )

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
                modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onRescan)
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
                modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onTogglePlayerCard)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Lyrics, "Открыть плеер / текст", modifier = Modifier.size(20.dp))
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onToggleTheme)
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
    }
}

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
    onSeekTo: (Long) -> Unit,
    onOpenLyrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth().height(72.dp),
        shape = RoundedCornerShape(26.dp),
        color = colors.container,
        tonalElevation = 8.dp,
        shadowElevation = 10.dp
    ) {
        Row(
            modifier = Modifier.fillMaxSize().clickable(onClick = onOpenLyrics).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ArtworkImage(track?.artPath, track?.title, shape = RoundedCornerShape(14.dp), decodeSizePx = 112, modifier = Modifier.size(46.dp))
            Column(Modifier.width(180.dp)) {
                Text(track?.title ?: "Ничего не играет", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track?.artist ?: "Выберите трек", style = MaterialTheme.typography.labelSmall, color = colors.content.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            WavySeekBar(
                positionMsFlow = positionMsFlow,
                durationMs = durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 0L,
                isPlaying = isPlaying,
                onSeekTo = onSeekTo,
                activeColor = colors.accent,
                inactiveColor = colors.content.copy(alpha = 0.24f),
                thumbRadiusDp = 5.dp,
                modifier = Modifier.weight(1f).height(24.dp)
            )
            IconButton(onClick = onPrev) { Icon(Icons.Rounded.SkipPrevious, "Назад", tint = colors.content) }
            Surface(shape = CircleShape, color = colors.playPauseContainer, modifier = Modifier.size(42.dp).clip(CircleShape).clickable(onClick = onPlayPause)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Воспроизведение", tint = colors.playPauseContent)
                }
            }
            IconButton(onClick = onNext) { Icon(Icons.Rounded.SkipNext, "Далее", tint = colors.content) }
            IconButton(onClick = onOpenLyrics) { Icon(Icons.Rounded.OpenInFull, "На весь экран (F)", tint = colors.content) }
        }
    }
}
