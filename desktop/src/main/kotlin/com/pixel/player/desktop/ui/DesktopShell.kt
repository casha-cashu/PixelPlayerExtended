package com.pixel.player.desktop.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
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
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.RepeatMode
import com.pixel.player.desktop.data.ThemeMode
import com.pixel.player.desktop.state.DesktopDestination
import com.pixel.player.desktop.state.DesktopPlayerController
import com.pixel.player.desktop.state.RightPaneTab
import com.pixel.player.desktop.ui.components.ArtworkImage
import com.pixel.player.desktop.ui.components.WaveformSeekBar
import com.pixel.player.desktop.ui.components.formatDurationMs
import com.pixel.player.desktop.ui.lyrics.DesktopLyricsPane
import com.pixel.player.desktop.ui.lyrics.FetchLyricsDesktopDialog
import com.pixel.player.desktop.ui.lyrics.FullscreenLyricsOverlay
import com.pixel.player.desktop.ui.screens.AlbumsScreen
import com.pixel.player.desktop.ui.screens.ArtistsScreen
import com.pixel.player.desktop.ui.screens.EqualizerScreen
import com.pixel.player.desktop.ui.screens.HomeScreen
import com.pixel.player.desktop.ui.screens.PlaylistsScreen
import com.pixel.player.desktop.ui.screens.SettingsScreen
import com.pixel.player.desktop.ui.screens.StatsScreen
import com.pixel.player.desktop.ui.screens.SyncScreen
import com.pixel.player.desktop.ui.screens.TracksScreen
import com.pixel.player.desktop.ui.theme.DynamicPaletteExtractor
import com.pixel.player.desktop.ui.theme.PixelDesktopTheme
import androidx.compose.ui.graphics.Color

@Composable
fun DesktopApp(
    controller: DesktopPlayerController,
    appIcon: ImageBitmap?
) {
    val state by controller.uiState.collectAsState()
    val playback by controller.playbackFlow.collectAsState()

    val seedColor = remember(state.currentTrack?.artPath, state.settings.dynamicPalette) {
        if (state.settings.dynamicPalette) DynamicPaletteExtractor.extractSeedColor(state.currentTrack?.artPath)
        else Color(0xFF6750A4)
    }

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

    PixelDesktopTheme(seedColor = seedColor, themeMode = state.settings.themeMode) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val showRightPane = state.rightPaneOpen && maxWidth >= 980.dp

                Column(modifier = Modifier.fillMaxSize()) {
                    // Main 3-pane row
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        DesktopNavRail(
                            selected = state.destination,
                            appIcon = appIcon,
                            onSelect = controller::setDestination
                        )
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                        // Center workspace
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            TopSearchBar(
                                query = state.searchQuery,
                                onQueryChange = controller::setSearchQuery,
                                isScanning = state.isScanning,
                                scanStatus = state.scanProgress?.let { "${it.current}/${it.total}" },
                                themeMode = state.settings.themeMode,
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
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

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

                        // Right collapsible pane: Lyrics / Queue
                        if (showRightPane) {
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            Surface(
                                modifier = Modifier.width(390.dp).fillMaxHeight(),
                                color = MaterialTheme.colorScheme.surfaceContainerLow
                            ) {
                                Column(Modifier.fillMaxSize()) {
                                    TabRow(selectedTabIndex = state.rightPaneTab.ordinal) {
                                        Tab(
                                            selected = state.rightPaneTab == RightPaneTab.LYRICS,
                                            onClick = { controller.setRightPaneTab(RightPaneTab.LYRICS) },
                                            text = { Text("Текст") }
                                        )
                                        Tab(
                                            selected = state.rightPaneTab == RightPaneTab.QUEUE,
                                            onClick = { controller.setRightPaneTab(RightPaneTab.QUEUE) },
                                            text = { Text("Очередь (${state.queue.size})") }
                                        )
                                    }
                                    when (state.rightPaneTab) {
                                        RightPaneTab.LYRICS -> DesktopLyricsPane(
                                            track = state.currentTrack,
                                            lyrics = state.currentLyrics,
                                            romanizations = state.currentRomanizations,
                                            playback = playback,
                                            settings = state.settings,
                                            isLoadingLyrics = state.isLoadingLyrics,
                                            isTranslating = state.isTranslatingLyrics,
                                            isFullscreen = false,
                                            onSeekTo = controller::seekTo,
                                            onOpenSearch = controller::openLyricsSearchDialog,
                                            onTranslate = controller::translateCurrentLyrics,
                                            onDeleteTranslation = controller::deleteCurrentTranslation,
                                            onToggleTranslation = { controller.updateSettings { copy(showTranslation = !showTranslation) } },
                                            onToggleRomanization = { controller.updateSettings { copy(showRomanization = !showRomanization) } },
                                            onAdjustOffset = controller::adjustLyricsOffset,
                                            onResetLyrics = controller::resetCurrentLyrics,
                                            onToggleFullscreen = { controller.setFullscreenLyrics(true) }
                                        )
                                        RightPaneTab.QUEUE -> QueuePane(
                                            queue = state.queue,
                                            currentIndex = state.queueIndex,
                                            onPlayIndex = controller::playFromQueueIndex,
                                            onRemoveIndex = controller::removeFromQueue,
                                            onClear = controller::clearQueue
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                    // Bottom transport bar
                    BottomTransportBar(
                        track = state.currentTrack,
                        playback = playback,
                        waveform = state.currentWaveform,
                        shuffleEnabled = state.settings.shuffleEnabled,
                        repeatMode = state.settings.repeatMode,
                        volume = state.settings.volume,
                        muted = state.settings.muted,
                        onPlayPause = controller::togglePlayPause,
                        onPrev = controller::playPrevious,
                        onNext = controller::playNext,
                        onSeekTo = controller::seekTo,
                        onToggleShuffle = controller::toggleShuffle,
                        onCycleRepeat = controller::cycleRepeatMode,
                        onToggleFavorite = { state.currentTrack?.let(controller::toggleFavorite) },
                        onVolumeChange = controller::setVolume,
                        onToggleMute = controller::toggleMute,
                        onToggleLyrics = { controller.toggleRightPane(RightPaneTab.LYRICS) },
                        onToggleQueue = { controller.toggleRightPane(RightPaneTab.QUEUE) },
                        onOpenEq = { controller.setDestination(DesktopDestination.EQUALIZER) },
                        onFullscreen = { controller.setFullscreenLyrics(true) }
                    )
                }

                // Fullscreen immersive lyrics overlay
                AnimatedVisibility(
                    visible = state.isFullscreenLyrics,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    FullscreenLyricsOverlay(
                        track = state.currentTrack,
                        lyrics = state.currentLyrics,
                        romanizations = state.currentRomanizations,
                        waveform = state.currentWaveform,
                        playback = playback,
                        settings = state.settings,
                        isLoadingLyrics = state.isLoadingLyrics,
                        isTranslating = state.isTranslatingLyrics,
                        onClose = { controller.setFullscreenLyrics(false) },
                        onPlayPause = controller::togglePlayPause,
                        onPrevious = controller::playPrevious,
                        onNext = controller::playNext,
                        onSeekTo = controller::seekTo,
                        onToggleFavorite = { state.currentTrack?.let(controller::toggleFavorite) },
                        onToggleShuffle = controller::toggleShuffle,
                        onCycleRepeat = controller::cycleRepeatMode,
                        onOpenSearch = controller::openLyricsSearchDialog,
                        onTranslate = controller::translateCurrentLyrics,
                        onDeleteTranslation = controller::deleteCurrentTranslation,
                        onToggleTranslation = { controller.updateSettings { copy(showTranslation = !showTranslation) } },
                        onToggleRomanization = { controller.updateSettings { copy(showRomanization = !showRomanization) } },
                        onAdjustOffset = controller::adjustLyricsOffset,
                        onResetLyrics = controller::resetCurrentLyrics
                    )
                }

                // Online lyrics picker dialog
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
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp)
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
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        header = {
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = "PixelPlayer Extended",
                    modifier = Modifier.padding(top = 8.dp, bottom = 6.dp).size(36.dp).clip(RoundedCornerShape(10.dp))
                )
            }
        }
    ) {
        items.forEach { item ->
            NavigationRailItem(
                selected = selected == item.dest,
                onClick = { onSelect(item.dest) },
                icon = { Icon(item.icon, item.label, modifier = Modifier.size(20.dp)) },
                label = { Text(item.label, maxLines = 1, style = MaterialTheme.typography.labelSmall) }
            )
        }
    }
}

@Composable
private fun TopSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    isScanning: Boolean,
    scanStatus: String?,
    themeMode: ThemeMode,
    onRescan: () -> Unit,
    onToggleTheme: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Поиск треков, артистов, альбомов…") },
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
            modifier = Modifier.weight(1f).height(50.dp)
        )
        if (isScanning) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                scanStatus?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
            }
        } else {
            IconButton(onClick = onRescan) {
                Icon(Icons.Rounded.Refresh, "Пересканировать медиатеку")
            }
        }
        IconButton(onClick = onToggleTheme) {
            Icon(
                when (themeMode) {
                    ThemeMode.LIGHT -> Icons.Rounded.DarkMode
                    else -> Icons.Rounded.LightMode
                },
                "Сменить тему"
            )
        }
    }
}

@Composable
private fun QueuePane(
    queue: List<DesktopTrack>,
    currentIndex: Int,
    onPlayIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onClear: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Очередь воспроизведения", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text("Очистить", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClear).padding(4.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
            itemsIndexed(queue, key = { idx, t -> "${idx}_${t.id}" }) { idx, track ->
                val isCurrent = idx == currentIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f) else Color.Transparent)
                        .clickable { onPlayIndex(idx) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ArtworkImage(track.artPath, track.title, shape = RoundedCornerShape(6.dp), iconSize = 14.dp, modifier = Modifier.size(34.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.bodySmall, fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    IconButton(onClick = { onRemoveIndex(idx) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, "Убрать", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun BottomTransportBar(
    track: DesktopTrack?,
    playback: com.pixel.player.desktop.audio.PlaybackSnapshot,
    waveform: List<Float>,
    shuffleEnabled: Boolean,
    repeatMode: RepeatMode,
    volume: Float,
    muted: Boolean,
    onPlayPause: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleMute: () -> Unit,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onOpenEq: () -> Unit,
    onFullscreen: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().height(88.dp)) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Track info
            Row(Modifier.width(260.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(track?.artPath, track?.title, shape = RoundedCornerShape(12.dp), iconSize = 24.dp, modifier = Modifier.size(54.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(track?.title ?: "Ничего не играет", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(track?.artist ?: "Выберите трек", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (track != null) {
                        Text(track.qualityBadge, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                    }
                }
                if (track != null) {
                    IconButton(onClick = onToggleFavorite, modifier = Modifier.size(34.dp)) {
                        Icon(
                            if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            "Избранное",
                            modifier = Modifier.size(18.dp),
                            tint = if (track.isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Center controls + waveform
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onToggleShuffle, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Shuffle, "Перемешивание", modifier = Modifier.size(18.dp), tint = if (shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onPrev, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.SkipPrevious, "Назад")
                    }
                    FilledIconButton(
                        onClick = onPlayPause,
                        modifier = Modifier.size(42.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(if (playback.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Воспроизведение")
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.SkipNext, "Далее")
                    }
                    IconButton(onClick = onCycleRepeat, modifier = Modifier.size(34.dp)) {
                        Icon(
                            if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            "Повтор",
                            modifier = Modifier.size(18.dp),
                            tint = if (repeatMode != RepeatMode.OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                val dur = playback.durationMs.takeIf { it > 0L } ?: track?.durationMs ?: 1L
                val frac = (playback.positionMs.toFloat() / dur.coerceAtLeast(1L)).coerceIn(0f, 1f)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(formatDurationMs(playback.positionMs), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    WaveformSeekBar(
                        peaks = waveform,
                        progress = frac,
                        onSeekFraction = { onSeekTo((it * dur).toLong()) },
                        activeColor = MaterialTheme.colorScheme.primary,
                        inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f),
                        modifier = Modifier.weight(1f).height(26.dp)
                    )
                    Text(formatDurationMs(dur), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Right utility controls
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onToggleLyrics, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Lyrics, "Текст (L)", modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onToggleQueue, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.QueueMusic, "Очередь (Q)", modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onOpenEq, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.GraphicEq, "Эквалайзер", modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onFullscreen, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.OpenInFull, "Полноэкранный текст (F)", modifier = Modifier.size(19.dp))
                }
                IconButton(onClick = onToggleMute, modifier = Modifier.size(34.dp)) {
                    Icon(if (muted || volume <= 0.01f) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp, "Звук (M)", modifier = Modifier.size(19.dp))
                }
                Slider(
                    value = if (muted) 0f else volume,
                    onValueChange = onVolumeChange,
                    modifier = Modifier.width(88.dp)
                )
            }
        }
    }
}
