package com.pixel.player.desktop.state

import com.pixel.player.desktop.audio.MpvAudioEngine
import com.pixel.player.desktop.audio.PlaybackSnapshot
import com.pixel.player.desktop.data.DesktopAlbum
import com.pixel.player.desktop.data.DesktopArtist
import com.pixel.player.desktop.data.DesktopDatabase
import com.pixel.player.desktop.data.DesktopLibraryScanner
import com.pixel.player.desktop.data.DesktopPlaylist
import com.pixel.player.desktop.data.DesktopSettings
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.EqualizerState
import com.pixel.player.desktop.data.PlayHistoryEntry
import com.pixel.player.desktop.data.RepeatMode
import com.pixel.player.desktop.data.ScanProgress
import com.pixel.player.desktop.data.ThemeMode
import com.pixel.player.desktop.linux.MprisCallbacks
import com.pixel.player.desktop.linux.MprisController
import com.pixel.player.desktop.lyrics.DesktopExternalLyricsClient
import com.pixel.player.desktop.lyrics.DesktopGeminiLyricsClient
import com.pixel.player.desktop.lyrics.DesktopLyricsParser
import com.pixel.player.desktop.lyrics.DesktopRomanizer
import com.pixel.player.desktop.lyrics.LyricsSearchCandidate
import com.pixel.player.desktop.lyrics.ParsedLyrics
import com.pixel.player.desktop.ui.components.ArtworkBitmapCache
import com.pixel.player.sync.SyncManifest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.Closeable

enum class DesktopDestination {
    HOME,
    LIBRARY,
    SEARCH,
    STATS,
    EQUALIZER,
    SYNC,
    SETTINGS
}

enum class LibraryTab {
    TRACKS,
    ALBUMS,
    ARTISTS,
    PLAYLISTS,
    FAVORITES
}

enum class RightPaneTab {
    PLAYER,
    LYRICS,
    QUEUE
}

data class DesktopUiState(
    val tracks: List<DesktopTrack> = emptyList(),
    val albums: List<DesktopAlbum> = emptyList(),
    val artists: List<DesktopArtist> = emptyList(),
    val playlists: List<DesktopPlaylist> = emptyList(),
    val recentHistory: List<PlayHistoryEntry> = emptyList(),
    val queue: List<DesktopTrack> = emptyList(),
    val queueIndex: Int = -1,
    val currentTrack: DesktopTrack? = null,
    val currentLyrics: ParsedLyrics? = null,
    val currentRomanizations: List<String?> = emptyList(),
    val isScanning: Boolean = false,
    val scanProgress: ScanProgress? = null,
    val isLoadingLyrics: Boolean = false,
    val isSearchingLyrics: Boolean = false,
    val lyricsSearchResults: List<LyricsSearchCandidate> = emptyList(),
    val lyricsSearchError: String? = null,
    val showFetchLyricsDialog: Boolean = false,
    val isTranslatingLyrics: Boolean = false,
    val toastMessage: String? = null,
    val settings: DesktopSettings = DesktopSettings(),
    val mpvAvailable: Boolean = false,
    val mprisRegistered: Boolean = false,
    val destination: DesktopDestination = DesktopDestination.HOME,
    val libraryTab: LibraryTab = LibraryTab.TRACKS,
    val selectedAlbumKey: String? = null,
    val selectedArtistName: String? = null,
    val rightPaneTab: RightPaneTab = RightPaneTab.PLAYER,
    val rightPaneOpen: Boolean = true,
    val isFullscreenLyrics: Boolean = false,
    val searchQuery: String = ""
)

private data class MprisStateSnapshot(
    val trackId: String?,
    val title: String?,
    val artist: String?,
    val album: String?,
    val artPath: String?,
    val durationMs: Long?,
    val isPlaying: Boolean,
    val shuffle: Boolean,
    val repeat: RepeatMode,
    val volumePct: Int
)

class DesktopPlayerController(
    val database: DesktopDatabase = DesktopDatabase(),
    private val scanner: DesktopLibraryScanner = DesktopLibraryScanner(database),
    private val externalLyricsClient: DesktopExternalLyricsClient = DesktopExternalLyricsClient(),
    private val geminiLyricsClient: DesktopGeminiLyricsClient = DesktopGeminiLyricsClient(),
    private val onRequestRaise: () -> Unit = {},
    private val onRequestQuit: () -> Unit = {}
) : Closeable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val audioEngine = MpvAudioEngine(
        onTrackEnded = { scope.launch { handleTrackEnded() } }
    )

    val playbackFlow: StateFlow<PlaybackSnapshot> = audioEngine.snapshot

    // Split hot playback fields so 40ms position ticks NEVER recompose the whole window.
    private val _positionMsFlow = MutableStateFlow(0L)
    val positionMsFlow: StateFlow<Long> = _positionMsFlow.asStateFlow()

    private val _isPlayingFlow = MutableStateFlow(false)
    val isPlayingFlow: StateFlow<Boolean> = _isPlayingFlow.asStateFlow()

    private val _durationMsFlow = MutableStateFlow(0L)
    val durationMsFlow: StateFlow<Long> = _durationMsFlow.asStateFlow()

    private val _uiState = MutableStateFlow(
        DesktopUiState(
            settings = database.loadSettings(),
            mpvAvailable = audioEngine.isAvailable
        )
    )
    val uiState: StateFlow<DesktopUiState> = _uiState.asStateFlow()

    private val mprisController = MprisController(
        object : MprisCallbacks {
            override fun onPlay() { scope.launch { setPaused(false) } }
            override fun onPause() { scope.launch { setPaused(true) } }
            override fun onPlayPause() { scope.launch { togglePlayPause() } }
            override fun onStop() { scope.launch { stop() } }
            override fun onNext() { scope.launch { playNext() } }
            override fun onPrevious() { scope.launch { playPrevious() } }
            override fun onSeekByUs(offsetUs: Long) {
                scope.launch { seekRelative(offsetUs / 1000L) }
            }
            override fun onSeekToUs(positionUs: Long) {
                scope.launch { seekTo(positionUs / 1000L) }
            }
            override fun onRaise() = onRequestRaise()
            override fun onQuit() = onRequestQuit()
            override fun onSetShuffle(enabled: Boolean) {
                scope.launch { updateSettings { copy(shuffleEnabled = enabled) } }
            }
            override fun onSetLoopStatus(status: String) {
                val mode = when (status) {
                    "Track" -> RepeatMode.ONE
                    "Playlist" -> RepeatMode.ALL
                    else -> RepeatMode.OFF
                }
                scope.launch { updateSettings { copy(repeatMode = mode) } }
            }
            override fun onSetVolume(volume: Double) {
                scope.launch { setVolume(volume.toFloat()) }
            }
            override fun currentPositionUs(): Long = playbackFlow.value.positionMs * 1000L
        }
    )

    private var playRecordedForTrackId: String? = null
    private var accumulatedPlayMs: Long = 0L
    private var lastPlaybackSampleMs: Long = 0L

    private var saveSettingsJob: Job? = null
    @Volatile
    private var pendingSettingsToSave: DesktopSettings? = null

    init {
        val initialSettings = _uiState.value.settings
        audioEngine.setVolume(initialSettings.volume)
        audioEngine.setMuted(initialSettings.muted)
        audioEngine.setSpeed(initialSettings.playbackSpeed)
        audioEngine.setEqualizer(initialSettings.equalizer)

        scope.launch(Dispatchers.IO) {
            val mprisOk = mprisController.start()
            _uiState.update { it.copy(mprisRegistered = mprisOk) }
        }

        scope.launch {
            reloadFromDb()
            rescanLibrary()
        }

        externalLyricsClient.warmUpAppleToken()

        // Fast hot-field splitter (stays lightweight — NO D-Bus or SQLite calls here!)
        scope.launch {
            playbackFlow.collectLatest { snap ->
                if (_positionMsFlow.value != snap.positionMs) _positionMsFlow.value = snap.positionMs
                if (_isPlayingFlow.value != snap.isPlaying) _isPlayingFlow.value = snap.isPlaying
                if (_durationMsFlow.value != snap.durationMs) _durationMsFlow.value = snap.durationMs
                trackPlayHistory(snap, _uiState.value.currentTrack)
            }
        }

        // Deduplicated MPRIS updates strictly on Dispatchers.IO (never fires on 40ms position ticks)
        scope.launch(Dispatchers.IO) {
            combine(_uiState, playbackFlow) { state, snap ->
                val t = state.currentTrack
                Triple(
                    MprisStateSnapshot(
                        trackId = t?.id,
                        title = t?.title,
                        artist = t?.artist,
                        album = t?.album,
                        artPath = t?.artPath,
                        durationMs = t?.durationMs,
                        isPlaying = snap.isPlaying,
                        shuffle = state.settings.shuffleEnabled,
                        repeat = state.settings.repeatMode,
                        volumePct = (snap.volume * 100f).toInt()
                    ),
                    t,
                    snap.volume
                )
            }
                .distinctUntilChanged { a, b -> a.first == b.first }
                .collectLatest { (mprisSnap, track, vol) ->
                    mprisController.updateState(
                        track = track,
                        playing = mprisSnap.isPlaying,
                        shuffle = mprisSnap.shuffle,
                        repeat = mprisSnap.repeat,
                        vol = vol
                    )
                }
        }
    }

    private fun trackPlayHistory(snap: PlaybackSnapshot, track: DesktopTrack?) {
        if (track == null || !snap.isPlaying) {
            lastPlaybackSampleMs = 0L
            return
        }
        val now = System.currentTimeMillis()
        if (lastPlaybackSampleMs > 0L && now - lastPlaybackSampleMs < 2000L) {
            accumulatedPlayMs += (now - lastPlaybackSampleMs)
        }
        lastPlaybackSampleMs = now
        if (accumulatedPlayMs >= 15_000L && playRecordedForTrackId != track.id) {
            playRecordedForTrackId = track.id
            val playedMs = accumulatedPlayMs
            scope.launch(Dispatchers.IO) {
                database.recordPlay(track.id, playedMs)
                val history = database.getRecentHistory(80)
                val refreshed = database.getAllTracks()
                updateLibraryLists(refreshed, history)
            }
        }
    }

    private suspend fun reloadFromDb() {
        val (tracks, playlists, history) = withContext(Dispatchers.IO) {
            Triple(database.getAllTracks(), database.getPlaylists(), database.getRecentHistory(80))
        }
        _uiState.update { state ->
            val current = state.currentTrack?.let { ct -> tracks.find { it.id == ct.id } ?: ct }
            state.copy(
                tracks = tracks,
                albums = buildAlbums(tracks),
                artists = buildArtists(tracks),
                playlists = playlists,
                recentHistory = history,
                currentTrack = current
            )
        }
        scope.launch(Dispatchers.IO) {
            ArtworkBitmapCache.preloadThumbnails(tracks.mapNotNull { it.artPath }.distinct(), 96)
        }
    }

    private fun updateLibraryLists(tracks: List<DesktopTrack>, history: List<PlayHistoryEntry>) {
        _uiState.update { state ->
            state.copy(
                tracks = tracks,
                albums = buildAlbums(tracks),
                artists = buildArtists(tracks),
                recentHistory = history,
                currentTrack = state.currentTrack?.let { ct -> tracks.find { it.id == ct.id } ?: ct }
            )
        }
    }

    fun rescanLibrary() {
        if (_uiState.value.isScanning) return
        val folders = _uiState.value.settings.musicFolders
        _uiState.update { it.copy(isScanning = true, scanProgress = null) }
        scope.launch {
            val tracks = scanner.scanFolders(folders) { progress ->
                _uiState.update { it.copy(scanProgress = progress) }
            }
            val (playlists, history) = withContext(Dispatchers.IO) {
                database.getPlaylists() to database.getRecentHistory(80)
            }
            _uiState.update { state ->
                val cur = state.currentTrack?.let { ct -> tracks.find { it.id == ct.id } ?: ct }
                state.copy(
                    tracks = tracks,
                    albums = buildAlbums(tracks),
                    artists = buildArtists(tracks),
                    playlists = playlists,
                    recentHistory = history,
                    currentTrack = cur,
                    isScanning = false,
                    scanProgress = null
                )
            }
            val cur = _uiState.value.currentTrack
            if (cur != null && _uiState.value.currentLyrics == null) {
                loadLyricsForTrack(cur, allowOnline = false)
            }
            scope.launch(Dispatchers.IO) {
                ArtworkBitmapCache.preloadThumbnails(tracks.mapNotNull { it.artPath }.distinct(), 96)
            }
        }
    }

    fun playTrack(track: DesktopTrack, newQueue: List<DesktopTrack>? = null, startPositionMs: Long = 0L) {
        val queue = newQueue ?: _uiState.value.queue.ifEmpty { _uiState.value.tracks }
        val index = queue.indexOfFirst { it.id == track.id }.takeIf { it >= 0 } ?: 0
        playRecordedForTrackId = null
        accumulatedPlayMs = 0L
        lastPlaybackSampleMs = 0L

        _uiState.update {
            it.copy(
                queue = queue,
                queueIndex = index,
                currentTrack = track,
                currentLyrics = null,
                currentRomanizations = emptyList(),
                isLoadingLyrics = true
            )
        }
        audioEngine.playFile(track.filePath, startPositionMs = startPositionMs, autoPlay = true)
        loadLyricsForTrack(track, allowOnline = true)
    }

    fun playFromQueueIndex(index: Int) {
        val q = _uiState.value.queue
        if (index !in q.indices) return
        playTrack(q[index], q)
    }

    fun addToQueue(track: DesktopTrack) {
        _uiState.update { state ->
            val updated = state.queue + track
            state.copy(
                queue = updated,
                queueIndex = if (state.queueIndex < 0) 0 else state.queueIndex,
                toastMessage = "Добавлено в очередь: ${track.title}"
            )
        }
    }

    fun playNextInQueue(track: DesktopTrack) {
        _uiState.update { state ->
            val insertAt = (state.queueIndex + 1).coerceIn(0, state.queue.size)
            val updated = state.queue.toMutableList().apply { add(insertAt, track) }
            state.copy(queue = updated, toastMessage = "Далее: ${track.title}")
        }
    }

    fun removeFromQueue(index: Int) {
        _uiState.update { state ->
            if (index !in state.queue.indices) return@update state
            val updated = state.queue.toMutableList().apply { removeAt(index) }
            val newIdx = when {
                updated.isEmpty() -> -1
                index < state.queueIndex -> state.queueIndex - 1
                index == state.queueIndex -> state.queueIndex.coerceAtMost(updated.lastIndex)
                else -> state.queueIndex
            }
            state.copy(queue = updated, queueIndex = newIdx)
        }
    }

    fun clearQueue() {
        val current = _uiState.value.currentTrack
        _uiState.update {
            it.copy(
                queue = if (current != null) listOf(current) else emptyList(),
                queueIndex = if (current != null) 0 else -1
            )
        }
    }

    fun togglePlayPause() {
        val snap = playbackFlow.value
        val state = _uiState.value
        if (state.currentTrack == null) {
            state.tracks.firstOrNull()?.let { playTrack(it, state.tracks) }
            return
        }
        if (snap.eofReached) {
            audioEngine.seekTo(0L)
            audioEngine.setPaused(false)
        } else {
            audioEngine.setPaused(snap.isPlaying)
        }
    }

    fun setPaused(paused: Boolean) = audioEngine.setPaused(paused)

    fun stop() = audioEngine.stop()

    fun seekTo(positionMs: Long) {
        val dur = playbackFlow.value.durationMs.takeIf { it > 0L } ?: _uiState.value.currentTrack?.durationMs ?: 0L
        val target = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        audioEngine.seekTo(target)
    }

    fun seekRelative(deltaMs: Long) = seekTo(playbackFlow.value.positionMs + deltaMs)

    fun playNext() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val nextIdx = if (state.settings.shuffleEnabled && state.queue.size > 1) {
            val candidates = state.queue.indices.filter { it != state.queueIndex }
            candidates.random()
        } else {
            val raw = state.queueIndex + 1
            if (raw < state.queue.size) raw else 0
        }
        playTrack(state.queue[nextIdx], state.queue)
    }

    fun playPrevious() {
        if (playbackFlow.value.positionMs > 3000L) {
            seekTo(0L)
            return
        }
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        val prevIdx = if (state.queueIndex > 0) state.queueIndex - 1 else state.queue.lastIndex
        playTrack(state.queue[prevIdx], state.queue)
    }

    private fun handleTrackEnded() {
        val state = _uiState.value
        if (state.queue.isEmpty()) return
        when (state.settings.repeatMode) {
            RepeatMode.ONE -> {
                audioEngine.seekTo(0L)
                audioEngine.setPaused(false)
            }
            RepeatMode.ALL -> playNext()
            RepeatMode.OFF -> {
                if (state.queueIndex + 1 < state.queue.size || state.settings.shuffleEnabled) {
                    playNext()
                }
            }
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        audioEngine.setVolume(clamped)
        if (clamped > 0f && _uiState.value.settings.muted) {
            audioEngine.setMuted(false)
            updateSettings { copy(volume = clamped, muted = false) }
        } else {
            updateSettings { copy(volume = clamped) }
        }
    }

    fun adjustVolume(delta: Float) = setVolume(_uiState.value.settings.volume + delta)

    fun toggleMute() {
        val muted = !_uiState.value.settings.muted
        audioEngine.setMuted(muted)
        updateSettings { copy(muted = muted) }
    }

    fun toggleShuffle() = updateSettings { copy(shuffleEnabled = !shuffleEnabled) }

    fun cycleRepeatMode() = updateSettings {
        copy(
            repeatMode = when (repeatMode) {
                RepeatMode.OFF -> RepeatMode.ALL
                RepeatMode.ALL -> RepeatMode.ONE
                RepeatMode.ONE -> RepeatMode.OFF
            }
        )
    }

    fun setEqualizer(eq: EqualizerState) {
        audioEngine.setEqualizer(eq)
        updateSettings { copy(equalizer = eq) }
    }

    fun toggleFavorite(track: DesktopTrack) {
        val next = !track.isFavorite
        scope.launch(Dispatchers.IO) { database.setFavorite(track.id, next) }
        _uiState.update { state ->
            val updated = state.tracks.map { if (it.id == track.id) it.copy(isFavorite = next) else it }
            val updatedQueue = state.queue.map { if (it.id == track.id) it.copy(isFavorite = next) else it }
            state.copy(
                tracks = updated,
                queue = updatedQueue,
                currentTrack = if (state.currentTrack?.id == track.id) state.currentTrack.copy(isFavorite = next) else state.currentTrack
            )
        }
    }

    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        scope.launch(Dispatchers.IO) {
            database.createPlaylist(name)
            val playlists = database.getPlaylists()
            _uiState.update { it.copy(playlists = playlists) }
        }
    }

    fun renamePlaylist(id: String, name: String) {
        if (name.isBlank()) return
        scope.launch(Dispatchers.IO) {
            database.renamePlaylist(id, name)
            val playlists = database.getPlaylists()
            _uiState.update { it.copy(playlists = playlists) }
        }
    }

    fun deletePlaylist(id: String) {
        scope.launch(Dispatchers.IO) {
            database.deletePlaylist(id)
            val playlists = database.getPlaylists()
            _uiState.update { it.copy(playlists = playlists) }
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        scope.launch(Dispatchers.IO) {
            database.addTrackToPlaylist(playlistId, trackId)
            val playlists = database.getPlaylists()
            _uiState.update {
                it.copy(
                    playlists = playlists,
                    toastMessage = "Трек добавлен в плейлист"
                )
            }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, position: Int) {
        scope.launch(Dispatchers.IO) {
            database.removeTrackFromPlaylist(playlistId, position)
            val playlists = database.getPlaylists()
            _uiState.update { it.copy(playlists = playlists) }
        }
    }

    private fun loadLyricsForTrack(track: DesktopTrack, allowOnline: Boolean) {
        scope.launch {
            _uiState.update { it.copy(isLoadingLyrics = true) }
            val stored = withContext(Dispatchers.IO) { database.getLyrics(track.id) }
            if (stored != null) {
                val parsed = withContext(Dispatchers.Default) {
                    DesktopLyricsParser.parse(stored.rawContent, stored.provider, stored.syncOffsetMs)
                }
                applyLyricsIfCurrent(track.id, parsed)
                return@launch
            }
            if (!allowOnline) {
                if (_uiState.value.currentTrack?.id == track.id) {
                    _uiState.update { it.copy(isLoadingLyrics = false) }
                }
                return@launch
            }
            val found = runCatching {
                externalLyricsClient.searchForTrack(track, _uiState.value.settings.enabledLyricsProviders)
            }.getOrDefault(emptyList())
            val best = found.firstOrNull { it.isSynced } ?: found.firstOrNull()
            if (best != null) {
                val parsed = withContext(Dispatchers.IO) {
                    database.saveLyrics(track.id, best.rawContent, best.providerName, 0, userEdited = false)
                    DesktopLyricsParser.parse(best.rawContent, best.providerName, 0)
                }
                applyLyricsIfCurrent(track.id, parsed)
            } else if (_uiState.value.currentTrack?.id == track.id) {
                _uiState.update { it.copy(currentLyrics = null, currentRomanizations = emptyList(), isLoadingLyrics = false) }
            }
        }
    }

    private suspend fun applyLyricsIfCurrent(trackId: String, parsed: ParsedLyrics) {
        val romanizations = withContext(Dispatchers.IO) {
            if (parsed.isSynced) {
                parsed.syncedLines.map { line -> DesktopRomanizer.romanize(line.text) }
            } else {
                parsed.plainLines.map { line -> DesktopRomanizer.romanize(line) }
            }
        }
        if (_uiState.value.currentTrack?.id == trackId) {
            _uiState.update {
                it.copy(
                    currentLyrics = parsed,
                    currentRomanizations = romanizations,
                    isLoadingLyrics = false
                )
            }
        }
    }

    fun openLyricsSearchDialog() {
        val track = _uiState.value.currentTrack ?: return
        _uiState.update { it.copy(showFetchLyricsDialog = true, lyricsSearchError = null) }
        searchLyricsOnline(track.title, track.artist)
    }

    fun dismissLyricsSearchDialog() {
        _uiState.update { it.copy(showFetchLyricsDialog = false, lyricsSearchError = null) }
    }

    fun searchLyricsOnline(title: String, artist: String?) {
        val track = _uiState.value.currentTrack
        val matchesCurrentTrack = track != null &&
            title.trim().equals(track.title.trim(), ignoreCase = true) &&
            (artist.orEmpty().trim().isEmpty() || artist.orEmpty().trim().equals(track.artist.trim(), ignoreCase = true))
        _uiState.update { it.copy(isSearchingLyrics = true, lyricsSearchError = null) }
        scope.launch {
            val results = runCatching {
                externalLyricsClient.searchByQuery(
                    title = title,
                    artist = artist,
                    album = if (matchesCurrentTrack) track.album else "",
                    durationSec = if (matchesCurrentTrack) (track.durationMs / 1000L).toInt() else 0,
                    enabledProviderIds = _uiState.value.settings.enabledLyricsProviders,
                    fastAutoMode = false
                )
            }
            results.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isSearchingLyrics = false,
                        lyricsSearchResults = list,
                        lyricsSearchError = if (list.isEmpty()) "Тексты не найдены" else null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSearchingLyrics = false,
                        lyricsSearchError = err.message ?: "Ошибка поиска"
                    )
                }
            }
        }
    }

    fun pickLyricsCandidate(candidate: LyricsSearchCandidate) {
        val track = _uiState.value.currentTrack ?: return
        _uiState.update { it.copy(showFetchLyricsDialog = false, toastMessage = "Текст загружен: ${candidate.providerName}") }
        scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                database.saveLyrics(track.id, candidate.rawContent, candidate.providerName, 0, userEdited = true)
                DesktopLyricsParser.parse(candidate.rawContent, candidate.providerName, 0)
            }
            applyLyricsIfCurrent(track.id, parsed)
        }
    }

    fun resetCurrentLyrics() {
        val track = _uiState.value.currentTrack ?: return
        _uiState.update { it.copy(currentLyrics = null, currentRomanizations = emptyList(), toastMessage = "Текст сброшен") }
        scope.launch(Dispatchers.IO) {
            database.deleteLyrics(track.id)
        }
    }

    fun adjustLyricsOffset(deltaMs: Int) {
        val track = _uiState.value.currentTrack ?: return
        val cur = _uiState.value.currentLyrics ?: return
        val next = (cur.syncOffsetMs + deltaMs).coerceIn(-10_000, 10_000)
        _uiState.update { it.copy(currentLyrics = cur.copy(syncOffsetMs = next)) }
        scope.launch(Dispatchers.IO) {
            database.updateLyricsOffset(track.id, next)
        }
    }

    fun translateCurrentLyrics(regenerate: Boolean = false) {
        val track = _uiState.value.currentTrack ?: return
        val currentLyrics = _uiState.value.currentLyrics ?: return
        val settings = _uiState.value.settings
        if (settings.geminiApiKey.isBlank()) {
            _uiState.update { it.copy(toastMessage = "Укажите Gemini API key в Настройках") }
            return
        }
        val baseLyrics = if (regenerate && currentLyrics.hasTranslation) {
            val stripped = DesktopLyricsParser.stripTranslations(currentLyrics.rawContent)
            DesktopLyricsParser.parse(stripped, currentLyrics.provider, currentLyrics.syncOffsetMs)
        } else {
            currentLyrics
        }

        _uiState.update { it.copy(isTranslatingLyrics = true) }
        scope.launch {
            val result = geminiLyricsClient.translateLyrics(
                apiKey = settings.geminiApiKey,
                model = settings.geminiModel,
                thinkingLevel = settings.geminiThinkingLevel,
                googleSearchEnabled = settings.geminiGoogleSearch,
                targetLanguage = settings.geminiTargetLanguage,
                trackTitle = track.title,
                trackArtist = track.artist,
                lyrics = baseLyrics
            )
            result.onSuccess { translatedRaw ->
                val parsed = withContext(Dispatchers.IO) {
                    database.saveLyrics(track.id, translatedRaw, currentLyrics.provider, currentLyrics.syncOffsetMs, userEdited = true)
                    DesktopLyricsParser.parse(translatedRaw, currentLyrics.provider, currentLyrics.syncOffsetMs)
                }
                applyLyricsIfCurrent(track.id, parsed)
                _uiState.update { it.copy(isTranslatingLyrics = false, toastMessage = "Перевод готов") }
            }.onFailure { err ->
                _uiState.update { it.copy(isTranslatingLyrics = false, toastMessage = "Ошибка Gemini: ${err.message}") }
            }
        }
    }

    fun deleteCurrentTranslation() {
        val track = _uiState.value.currentTrack ?: return
        val cur = _uiState.value.currentLyrics ?: return
        _uiState.update { it.copy(toastMessage = "Перевод удалён") }
        scope.launch {
            val parsed = withContext(Dispatchers.IO) {
                val stripped = DesktopLyricsParser.stripTranslations(cur.rawContent)
                database.saveLyrics(track.id, stripped, cur.provider, cur.syncOffsetMs, userEdited = true)
                DesktopLyricsParser.parse(stripped, cur.provider, cur.syncOffsetMs)
            }
            applyLyricsIfCurrent(track.id, parsed)
        }
    }

    fun setDestination(destination: DesktopDestination) {
        _uiState.update {
            if (destination == DesktopDestination.LIBRARY && it.destination == DesktopDestination.LIBRARY) {
                it.copy(selectedAlbumKey = null, selectedArtistName = null)
            } else {
                it.copy(destination = destination)
            }
        }
    }

    fun setLibraryTab(tab: LibraryTab) {
        _uiState.update {
            it.copy(
                destination = DesktopDestination.LIBRARY,
                libraryTab = tab,
                selectedAlbumKey = null,
                selectedArtistName = null
            )
        }
    }

    fun openAlbum(albumKey: String) {
        _uiState.update {
            it.copy(
                destination = DesktopDestination.LIBRARY,
                selectedAlbumKey = albumKey,
                selectedArtistName = null
            )
        }
    }

    fun openArtist(artistName: String) {
        _uiState.update {
            it.copy(
                destination = DesktopDestination.LIBRARY,
                selectedArtistName = artistName,
                selectedAlbumKey = null
            )
        }
    }

    fun clearLibraryDetail() {
        _uiState.update { it.copy(selectedAlbumKey = null, selectedArtistName = null) }
    }

    fun focusSearch() {
        _uiState.update { it.copy(destination = DesktopDestination.SEARCH) }
    }

    fun setRightPaneTab(tab: RightPaneTab) {
        _uiState.update { it.copy(rightPaneTab = tab, rightPaneOpen = true) }
    }

    fun toggleRightPane(tab: RightPaneTab? = null) {
        _uiState.update { state ->
            when {
                tab != null && (!state.rightPaneOpen || state.rightPaneTab != tab) ->
                    state.copy(rightPaneOpen = true, rightPaneTab = tab)
                else -> state.copy(rightPaneOpen = !state.rightPaneOpen)
            }
        }
    }

    fun setFullscreenLyrics(fullscreen: Boolean) {
        _uiState.update { it.copy(isFullscreenLyrics = fullscreen) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { state ->
            val goSearch = query.isNotBlank() && state.destination != DesktopDestination.SEARCH
            state.copy(
                searchQuery = query,
                destination = if (goSearch) DesktopDestination.SEARCH else state.destination
            )
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun addMusicFolder(path: String) {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return
        updateSettings {
            copy(musicFolders = (musicFolders + trimmed).distinct())
        }
        rescanLibrary()
    }

    fun removeMusicFolder(path: String) {
        updateSettings { copy(musicFolders = musicFolders - path) }
        rescanLibrary()
    }

    fun updateSettings(transform: DesktopSettings.() -> DesktopSettings) {
        var updatedSnapshot: DesktopSettings? = null
        _uiState.update { state ->
            val updated = state.settings.transform().copy(updatedAtMs = System.currentTimeMillis())
            updatedSnapshot = updated
            state.copy(settings = updated)
        }
        val toSave = updatedSnapshot ?: return
        pendingSettingsToSave = toSave
        saveSettingsJob?.cancel()
        saveSettingsJob = scope.launch(Dispatchers.IO) {
            delay(300L)
            val latest = pendingSettingsToSave ?: return@launch
            pendingSettingsToSave = null
            database.saveSettings(latest)
        }
    }

    fun setThemeMode(mode: ThemeMode) = updateSettings { copy(themeMode = mode) }

    fun exportSyncManifest(): SyncManifest = database.exportSyncManifest(_uiState.value.settings)

    private fun buildAlbums(tracks: List<DesktopTrack>): List<DesktopAlbum> =
        tracks.groupBy { "${it.albumArtist.lowercase()}||${it.album.lowercase()}" }
            .map { (key, list) ->
                val first = list.first()
                DesktopAlbum(
                    key = key,
                    name = first.album,
                    artist = first.albumArtist.ifBlank { first.artist },
                    year = list.map { it.year }.filter { it > 0 }.maxOrNull() ?: 0,
                    artPath = list.firstNotNullOfOrNull { it.artPath },
                    trackCount = list.size,
                    totalDurationMs = list.sumOf { it.durationMs }
                )
            }
            .sortedBy { it.name.lowercase() }

    private fun buildArtists(tracks: List<DesktopTrack>): List<DesktopArtist> =
        tracks.groupBy { it.artist.lowercase() }
            .map { (_, list) ->
                DesktopArtist(
                    name = list.first().artist,
                    trackCount = list.size,
                    albumCount = list.map { it.album.lowercase() }.distinct().size,
                    artPath = list.firstNotNullOfOrNull { it.artPath }
                )
            }
            .sortedBy { it.name.lowercase() }

    override fun close() {
        saveSettingsJob?.cancel()
        pendingSettingsToSave?.let { unsaved ->
            pendingSettingsToSave = null
            runCatching { database.saveSettings(unsaved) }
        }
        mprisController.close()
        audioEngine.close()
        database.close()
        scope.cancel()
    }
}
