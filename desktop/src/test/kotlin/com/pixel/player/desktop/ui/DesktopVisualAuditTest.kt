package com.pixel.player.desktop.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import com.pixel.player.desktop.data.DesktopAlbum
import com.pixel.player.desktop.data.DesktopArtist
import com.pixel.player.desktop.data.DesktopDatabase
import com.pixel.player.desktop.data.DesktopPaths
import com.pixel.player.desktop.data.DesktopPlaylist
import com.pixel.player.desktop.data.DesktopSettings
import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.PlayHistoryEntry
import com.pixel.player.desktop.data.ThemeMode
import com.pixel.player.desktop.lyrics.DesktopLyricsParser
import com.pixel.player.desktop.lyrics.LyricLine
import com.pixel.player.desktop.lyrics.LyricWord
import com.pixel.player.desktop.lyrics.ParsedLyrics
import com.pixel.player.desktop.state.DesktopDestination
import com.pixel.player.desktop.state.DesktopUiState
import com.pixel.player.desktop.state.LibraryTab
import com.pixel.player.desktop.state.RightPaneTab
import com.pixel.player.desktop.ui.components.ArtworkBitmapCache
import com.pixel.player.desktop.ui.components.WavySeekBar
import com.pixel.player.desktop.ui.lyrics.DesktopLyricRow
import com.pixel.player.desktop.ui.theme.DynamicPaletteExtractor
import com.pixel.player.desktop.ui.theme.PixelDesktopTheme
import com.pixel.player.desktop.ui.theme.buildAlbumPlayerColors
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.awt.Color as AwtColor
import java.awt.GradientPaint
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory

class DesktopVisualAuditTest {

    @Test
    fun positionTicksDoNotRecomposeSeekBarOrLyricRow() {
        val posFlow = MutableStateFlow(1000L)
        var seekBarRecompositions = 0
        var activeRowRecompositions = 0
        var inactiveRowRecompositions = 0

        val activeLine = LyricLine(
            timeMs = 0L,
            endMs = 5000L,
            text = "Put your money where your mouth be",
            words = listOf(
                LyricWord(0L, 600L, "Put", true),
                LyricWord(600L, 1200L, "your", true),
                LyricWord(1200L, 2000L, "money", true),
                LyricWord(2000L, 2800L, "where", true),
                LyricWord(2800L, 3500L, "your", true),
                LyricWord(3500L, 4200L, "mouth", true),
                LyricWord(4200L, 5000L, "be", true)
            )
        )
        val inactiveLine = LyricLine(
            timeMs = 5000L,
            endMs = 9000L,
            text = "Aye, aye, aye, aye"
        )
        val colors = buildAlbumPlayerColors(DynamicPaletteExtractor.DEFAULT_SEED, ThemeMode.DARK)

        val scene = ImageComposeScene(width = 800, height = 300, density = Density(1f)) {
            PixelDesktopTheme(ThemeMode.DARK) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val posState = posFlow.collectAsState()
                    Box(Modifier.fillMaxSize()) {
                        SideEffect { seekBarRecompositions++ }
                        WavySeekBar(
                            positionMsFlow = posFlow,
                            durationMs = 180_000L,
                            isPlaying = true,
                            onSeekTo = {},
                            activeColor = colors.accent,
                            inactiveColor = colors.content.copy(alpha = 0.2f),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    CountingLyricRow(
                        line = activeLine,
                        isActive = true,
                        distance = 0,
                        positionState = posState,
                        colors = colors,
                        onComposed = { activeRowRecompositions++ }
                    )
                    CountingLyricRow(
                        line = inactiveLine,
                        isActive = false,
                        distance = 1,
                        positionState = posState,
                        colors = colors,
                        onComposed = { inactiveRowRecompositions++ }
                    )
                }
            }
        }
        try {
            // Warm up initial composition & animation state
            var nano = 0L
            repeat(3) {
                nano += 16_000_000L
                scene.render(nano)
            }
            val baseSeek = seekBarRecompositions
            val baseActive = activeRowRecompositions
            val baseInactive = inactiveRowRecompositions

            val t0 = System.nanoTime()
            repeat(50) { i ->
                posFlow.value = 1000L + i * 40L
                nano += 16_000_000L
                scene.render(nano)
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            val avgFrameMs = elapsedMs / 50.0
            println("AUDIT_BENCH: 50 position ticks avgFrame=${"%.2f".format(avgFrameMs)}ms | seekDelta=${seekBarRecompositions - baseSeek} activeRowDelta=${activeRowRecompositions - baseActive} inactiveRowDelta=${inactiveRowRecompositions - baseInactive}")

            assertEquals(0, seekBarRecompositions - baseSeek, "WavySeekBar must NOT recompose on positionMsFlow ticks")
            assertEquals(0, activeRowRecompositions - baseActive, "Active word-synced row must NOT recompose on positionMsFlow ticks")
            assertEquals(0, inactiveRowRecompositions - baseInactive, "Inactive lyric row must NOT recompose on positionMsFlow ticks")
            assertTrue(avgFrameMs < 30.0, "Average frame render too slow: ${avgFrameMs}ms")
        } finally {
            scene.close()
        }
    }

    @Test
    fun fullscreenBlurredWordLyricsFrameTimeIsFast() {
        val fixture = loadRealOrSyntheticFixture()
        val posFlow = MutableStateFlow(13_220L)
        val state = DesktopUiState(
            tracks = fixture.tracks,
            albums = fixture.albums,
            artists = fixture.artists,
            playlists = fixture.playlists,
            currentTrack = fixture.currentTrack,
            currentLyrics = fixture.lyrics,
            currentRomanizations = List(fixture.lyrics.syncedLines.size) { null },
            isFullscreenLyrics = true,
            settings = DesktopSettings(
                themeMode = ThemeMode.DARK,
                dynamicPalette = true,
                lyricsBlurEnabled = true,
                lyricsBlurStrength = 2.0f,
                lyricsAlignment = "center"
            )
        )
        val scene = ImageComposeScene(width = 1360, height = 840, density = Density(1f)) {
            DesktopAppContent(
                state = state,
                positionMsFlow = posFlow,
                isPlaying = true,
                durationMs = fixture.currentTrack.durationMs,
                appIcon = null
            )
        }
        try {
            // Warm up layout, populate BlurredLyricBitmapCache, and let initial palette/focus transitions settle
            var nano = 0L
            repeat(40) {
                nano += 16_000_000L
                scene.render(nano)
            }
            val t0 = System.nanoTime()
            val hitsBefore = com.pixel.player.desktop.ui.lyrics.getBlurCacheStats().first
            val missesBefore = com.pixel.player.desktop.ui.lyrics.getBlurCacheStats().second
            repeat(50) { i ->
                // Step smoothly across the word "jeans" (13.20s..13.65s)
                posFlow.value = 13_220L + i * 8L
                nano += 16_000_000L
                scene.render(nano)
            }
            val elapsedMs = (System.nanoTime() - t0) / 1_000_000.0
            val avgFrameMs = elapsedMs / 50.0
            val (hitsAfter, missesAfter) = com.pixel.player.desktop.ui.lyrics.getBlurCacheStats()
            println("AUDIT_BENCH_FULLSCREEN_BLUR: 50 word-sweep ticks avgFrame=${"%.2f".format(avgFrameMs)}ms | blurHits=${hitsAfter - hitsBefore} blurMisses=${missesAfter - missesBefore}")
            assertTrue(missesAfter - missesBefore == 0L, "Blurred lyric bitmaps must hit cache during word sweep (misses=${missesAfter - missesBefore})")
            assertTrue(avgFrameMs < 35.0, "Fullscreen blurred word-sweep regressed in steady-state CPU raster: ${avgFrameMs}ms/frame")
        } finally {
            scene.close()
        }
    }

    @Test
    fun lyricRowFocusTransitionDoesNotRecomposeWhileSettling() {
        val posFlow = MutableStateFlow(1000L)
        val isActiveState = androidx.compose.runtime.mutableStateOf(false)
        var recompositions = 0
        val line = LyricLine(
            timeMs = 1000L,
            endMs = 3000L,
            text = "Smooth transition line",
            translation = "Плавная строка"
        )
        val colors = buildAlbumPlayerColors(DynamicPaletteExtractor.DEFAULT_SEED, ThemeMode.DARK)
        val scene = ImageComposeScene(width = 600, height = 200, density = Density(1f)) {
            val posState = posFlow.collectAsState()
            PixelDesktopTheme(ThemeMode.DARK) {
                Surface(color = colors.container) {
                    CountingLyricRow(
                        line = line,
                        isActive = isActiveState.value,
                        distance = if (isActiveState.value) 0 else 1,
                        positionState = posState,
                        colors = colors,
                        onComposed = { recompositions++ }
                    )
                }
            }
        }
        try {
            var nano = 0L
            repeat(3) {
                nano += 16_000_000L
                scene.render(nano)
            }
            // Flip active state -> allow exactly 1 recomposition for the state flip, then 0 while settling!
            isActiveState.value = true
            nano += 16_000_000L
            scene.render(nano)
            val afterFlip = recompositions
            repeat(20) {
                nano += 16_000_000L
                scene.render(nano)
            }
            assertEquals(afterFlip, recompositions, "Focus color/alpha/scale animations must not recompose DesktopLyricRow while settling")
        } finally {
            scene.close()
        }
    }

    @Composable
    private fun CountingLyricRow(
        line: LyricLine,
        isActive: Boolean,
        distance: Int,
        positionState: androidx.compose.runtime.State<Long>,
        colors: com.pixel.player.desktop.ui.theme.AlbumPlayerColors,
        onComposed: () -> Unit
    ) {
        SideEffect { onComposed() }
        DesktopLyricRow(
            line = line,
            romanization = null,
            isActive = isActive,
            distance = distance,
            positionState = positionState,
            isPlaying = true,
            syncOffsetMs = 0,
            baseFontSizeSp = 26f,
            showTranslation = true,
            showRomanization = false,
            showBackgroundVocals = true,
            blurEnabled = false,
            colors = colors,
            onClick = {}
        )
    }

    @Test
    fun renderAllAuditScreenshots() {
        val enabled = System.getProperty("pixelplayer.renderScreenshots")?.toBoolean() == true
        if (!enabled) return

        val outDir = File(
            System.getProperty("pixelplayer.screenshotDir")
                ?: "build/audit-screenshots"
        ).apply { mkdirs() }

        val fixture = loadRealOrSyntheticFixture()
        val appIcon = runCatching {
            val stream = DesktopVisualAuditTest::class.java.classLoader.getResourceAsStream("icons/pixelplayer_extended.png")
                ?: return@runCatching null
            ImageIO.read(stream)?.toComposeImageBitmap()
        }.getOrNull()

        // Preload album art bitmaps synchronously so offscreen frame renders real covers crisply!
        val distinctArts = (
            listOfNotNull(fixture.currentTrack.artPath) +
                fixture.albums.mapNotNull { it.artPath } +
                fixture.tracks.mapNotNull { it.artPath }
            )
            .distinct()
            .take(50)
        for (art in distinctArts) {
            ArtworkBitmapCache.preload(art, 96)
            ArtworkBitmapCache.preload(art, 112)
            ArtworkBitmapCache.preload(art, 160)
            ArtworkBitmapCache.preload(art, 220)
            ArtworkBitmapCache.preload(art, 240)
            ArtworkBitmapCache.preload(art, 280)
            ArtworkBitmapCache.preload(art, 320)
            ArtworkBitmapCache.preload(art, 420)
            ArtworkBitmapCache.preload(art, 512)
            DynamicPaletteExtractor.extractSeed(art)
        }

        val posFlow = MutableStateFlow(13_420L)
        val firstTrack = fixture.currentTrack
        val firstAlbum = fixture.albums.firstOrNull { a ->
            a.name.equals(firstTrack.album, ignoreCase = true)
        } ?: fixture.albums.first()
        val firstAlbumKey = firstAlbum.key
        listOfNotNull(firstTrack.artPath, firstAlbum.artPath).forEach { art ->
            listOf(96, 112, 160, 220, 240, 280, 320, 420, 512).forEach { sz ->
                ArtworkBitmapCache.preload(art, sz)
            }
        }

        val baseState = DesktopUiState(
            tracks = fixture.tracks,
            albums = fixture.albums,
            artists = fixture.artists,
            playlists = fixture.playlists,
            recentHistory = fixture.recentHistory,
            queue = fixture.tracks.take(12),
            queueIndex = 0,
            currentTrack = firstTrack,
            currentLyrics = fixture.lyrics,
            currentRomanizations = List(fixture.lyrics.syncedLines.size) { null },
            settings = DesktopSettings(
                musicFolders = listOf(DesktopPaths.defaultMusicDir.absolutePath),
                themeMode = ThemeMode.DARK,
                dynamicPalette = true,
                showTranslation = true,
                showRomanization = true,
                showBackgroundVocals = true,
                lyricsBlurEnabled = true,
                lyricsBlurStrength = 2.0f,
                lyricsAlignment = "center",
                volume = 0.72f,
                shuffleEnabled = true
            ),
            mpvAvailable = true,
            mprisRegistered = true
        )

        renderPng(
            file = File(outDir, "audit_home_1360x840.png"),
            width = 1360,
            height = 840,
            state = baseState.copy(destination = DesktopDestination.HOME, rightPaneTab = RightPaneTab.PLAYER),
            posFlow = posFlow,
            appIcon = appIcon
        )
        renderPng(
            file = File(outDir, "audit_library_1360x840.png"),
            width = 1360,
            height = 840,
            state = baseState.copy(
                destination = DesktopDestination.LIBRARY,
                libraryTab = LibraryTab.TRACKS,
                rightPaneTab = RightPaneTab.LYRICS
            ),
            posFlow = posFlow,
            appIcon = appIcon
        )
        renderPng(
            file = File(outDir, "audit_album_detail_1360x840.png"),
            width = 1360,
            height = 840,
            state = baseState.copy(
                destination = DesktopDestination.LIBRARY,
                selectedAlbumKey = firstAlbumKey,
                rightPaneTab = RightPaneTab.PLAYER
            ),
            posFlow = posFlow,
            appIcon = appIcon
        )
        renderPng(
            file = File(outDir, "audit_fullscreen_1360x840.png"),
            width = 1360,
            height = 840,
            state = baseState.copy(isFullscreenLyrics = true),
            posFlow = posFlow,
            appIcon = appIcon
        )
        renderPng(
            file = File(outDir, "audit_settings_1360x840.png"),
            width = 1360,
            height = 840,
            state = baseState.copy(destination = DesktopDestination.SETTINGS, rightPaneTab = RightPaneTab.PLAYER),
            posFlow = posFlow,
            appIcon = appIcon
        )
        renderPng(
            file = File(outDir, "audit_narrow_920x980.png"),
            width = 920,
            height = 980,
            state = baseState.copy(
                destination = DesktopDestination.LIBRARY,
                libraryTab = LibraryTab.TRACKS,
                rightPaneTab = RightPaneTab.PLAYER
            ),
            posFlow = posFlow,
            appIcon = appIcon
        )
        renderPng(
            file = File(outDir, "audit_short_1200x680.png"),
            width = 1200,
            height = 680,
            state = baseState.copy(destination = DesktopDestination.HOME, rightPaneTab = RightPaneTab.PLAYER),
            posFlow = posFlow,
            appIcon = appIcon
        )
        val jaLyrics = ParsedLyrics(
            rawContent = "",
            syncedLines = listOf(
                LyricLine(
                    timeMs = 10_000L,
                    endMs = 12_800L,
                    text = "変に色気あるから困った",
                    words = listOf(
                        LyricWord(10_000L, 10_900L, "変に", true),
                        LyricWord(10_900L, 11_700L, "色気", false),
                        LyricWord(11_700L, 12_200L, "あるから", false),
                        LyricWord(12_200L, 12_800L, "困った", false)
                    ),
                    translation = "Странно, но от этой харизмы я растерялся"
                ),
                LyricLine(
                    timeMs = 12_800L,
                    endMs = 16_000L,
                    text = "鏡よ鏡答えちゃって",
                    translation = "Зеркало, зеркало, ответь же"
                ),
                LyricLine(
                    timeMs = 16_000L,
                    endMs = 19_000L,
                    text = "革命道中",
                    translation = "На пути революции"
                )
            ),
            provider = "LyricsPlus"
        )
        val jaRoman = com.pixel.player.desktop.lyrics.DesktopRomanizer.romanizeLines(jaLyrics.syncedLines.map { it.text })
        renderPng(
            file = File(outDir, "audit_ja_lyrics_1360x840.png"),
            width = 1360,
            height = 840,
            state = baseState.copy(
                isFullscreenLyrics = true,
                currentLyrics = jaLyrics,
                currentRomanizations = jaRoman
            ),
            posFlow = MutableStateFlow(10_650L),
            appIcon = appIcon
        )
        println("AUDIT_SCREENSHOTS: wrote 8 PNGs to ${outDir.absolutePath}")
    }

    private fun renderPng(
        file: File,
        width: Int,
        height: Int,
        state: DesktopUiState,
        posFlow: MutableStateFlow<Long>,
        appIcon: androidx.compose.ui.graphics.ImageBitmap?
    ) {
        val scene = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            DesktopAppContent(
                state = state,
                positionMsFlow = posFlow,
                isPlaying = true,
                durationMs = state.currentTrack?.durationMs ?: 210_000L,
                appIcon = appIcon
            )
        }
        try {
            // Render a few frames so animations & layout settle completely
            var nano = 0L
            repeat(6) {
                nano += 120_000_000L
                scene.render(nano)
            }
            val image = scene.render(nano + 16_000_000L)
            val data = image.encodeToData(EncodedImageFormat.PNG)
                ?: error("Failed to encode PNG for ${file.name}")
            file.writeBytes(data.bytes)
        } finally {
            scene.close()
        }
    }

    private data class AuditFixture(
        val tracks: List<DesktopTrack>,
        val albums: List<DesktopAlbum>,
        val artists: List<DesktopArtist>,
        val playlists: List<DesktopPlaylist>,
        val recentHistory: List<PlayHistoryEntry>,
        val currentTrack: DesktopTrack,
        val lyrics: ParsedLyrics
    )

    private fun loadRealOrSyntheticFixture(): AuditFixture {
        val sampleLyrics = DesktopLyricsParser.parse(
            """
            [00:00.00]<00:00.20>I <00:00.80>wanna <00:01.60>stay <00:02.40>right <00:03.20>here <00:04.00>tonight
            [00:00.00]Я хочу остаться здесь сегодня ночью
            [00:05.00]<00:05.10>Pour<00:05.35>rion<00:05.60>s-<00:05.90>nous <00:06.20>revenir <00:06.80>sur <00:07.20>cette <00:07.60>his<00:07.90>toire ?
            [00:08.00]
            [00:09.00]<00:09.20>Put <00:09.80>your <00:10.50>body <00:11.60>on <00:12.60>my <00:13.20>jeans
            [bg:<00:09.50>(Put <00:10.20>your <00:11.00>body <00:11.90>on <00:12.70>my <00:13.30>jeans)]
            [00:15.50]Double C's, double cheats
            [00:20.00]Double trust within me
            [00:24.50]Keep it moving till the morning light
            [00:24.50]Не останавливайся до самого утра
            """.trimIndent(),
            provider = "Better Lyrics",
            syncOffsetMs = 0
        )

        val dbFile = DesktopPaths.dbFile
        if (dbFile.isFile) {
            val loaded = runCatching {
                DesktopDatabase(dbFile).use { db ->
                    val tracks = db.getAllTracks()
                    if (tracks.size < 3) return@use null
                    val albums = tracks.groupBy { "${it.albumArtist.lowercase()}||${it.album.lowercase()}" }
                        .map { (k, list) ->
                            val f = list.first()
                            DesktopAlbum(
                                key = k,
                                name = f.album,
                                artist = f.albumArtist.ifBlank { f.artist },
                                year = list.map { it.year }.filter { it > 0 }.maxOrNull() ?: 0,
                                artPath = list.firstNotNullOfOrNull { it.artPath },
                                trackCount = list.size,
                                totalDurationMs = list.sumOf { it.durationMs }
                            )
                        }
                        .sortedBy { it.name.lowercase() }
                    val artists = tracks.groupBy { it.artist.lowercase() }
                        .map { (_, list) ->
                            DesktopArtist(
                                name = list.first().artist,
                                trackCount = list.size,
                                albumCount = list.map { it.album.lowercase() }.distinct().size,
                                artPath = list.firstNotNullOfOrNull { it.artPath }
                            )
                        }
                        .sortedBy { it.name.lowercase() }
                    val preferred = tracks.firstOrNull {
                        it.artPath != null && File(it.artPath).isFile && it.title.contains("Stay", ignoreCase = true)
                    } ?: tracks.firstOrNull { it.artPath != null && File(it.artPath).isFile } ?: tracks.first()
                    val playlists = db.getPlaylists().ifEmpty {
                        listOf(DesktopPlaylist("p1", "Ночной микс", tracks.take(8).map { it.id }, 0L))
                    }
                    val history = db.getRecentHistory(12).ifEmpty {
                        tracks.take(8).mapIndexed { i, t ->
                            PlayHistoryEntry("h$i", t.id, t.title, t.artist, t.artPath, 1000L * i, 180_000L)
                        }
                    }
                    AuditFixture(tracks, albums, artists, playlists, history, preferred, sampleLyrics)
                }
            }.getOrNull()
            if (loaded != null) return loaded
        }

        // Synthetic fallback so CI passes even without ~/Music/PixelLibrary
        val tmp = createTempDirectory("px_audit").toFile()
        val covers = listOf(
            AwtColor(0xD8, 0xC8, 0x00) to AwtColor(0x52, 0x4A, 0x00),
            AwtColor(0x6D, 0x4A, 0xFF) to AwtColor(0x28, 0x16, 0x62),
            AwtColor(0x16, 0x9C, 0x86) to AwtColor(0x0B, 0x44, 0x3C),
            AwtColor(0xE0, 0x56, 0x7A) to AwtColor(0x5C, 0x18, 0x2F)
        ).mapIndexed { i, (c1, c2) ->
            val img = BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            g.paint = GradientPaint(0f, 0f, c1, 256f, 256f, c2)
            g.fillRect(0, 0, 256, 256)
            g.dispose()
            File(tmp, "cover_$i.png").also { ImageIO.write(img, "png", it) }.absolutePath
        }
        val tracks = listOf(
            DesktopTrack("t1", "/m/1.flac", "1.flac", "a1", 10, 0, "I Really Want to Stay at Your House", "Rosa Walton & Hallie Coggins", "Cyberpunk 2077 Radio Vol. 2", "Various Artists", "Electronic", 2020, 1, 1, 246_000L, 1411, 44100, 16, "FLAC", covers[0], isFavorite = true, playCount = 12),
            DesktopTrack("t2", "/m/2.flac", "2.flac", "a2", 10, 0, "jeans", "2hollis", "boy", "2hollis", "Electronic", 2024, 2, 1, 162_000L, 1411, 48000, 24, "FLAC", covers[1], isFavorite = false, playCount = 8),
            DesktopTrack("t3", "/m/3.flac", "3.flac", "a3", 10, 0, "миниюбка", "emoslut666", "сингл", "emoslut666", "Hyperpop", 2025, 3, 1, 134_000L, 2800, 96000, 24, "FLAC", covers[2], isFavorite = true, playCount = 5),
            DesktopTrack("t4", "/m/4.flac", "4.flac", "a4", 10, 0, "On The Way (ダンダンダダダン)", "Aina The End", "On The Way", "Aina The End", "J-Pop", 2025, 4, 1, 209_000L, 1411, 44100, 16, "FLAC", covers[3], isFavorite = false, playCount = 3)
        )
        val albums = tracks.mapIndexed { i, t ->
            DesktopAlbum("k$i", t.album, t.albumArtist, t.year, t.artPath, 1, t.durationMs)
        }
        val artists = tracks.map { t ->
            DesktopArtist(t.artist, 1, 1, t.artPath)
        }
        val playlists = listOf(DesktopPlaylist("p1", "Избранный микс", listOf("t1", "t3"), 0L))
        val history = tracks.mapIndexed { i, t -> PlayHistoryEntry("h$i", t.id, t.title, t.artist, t.artPath, 1000L * i, t.durationMs) }
        return AuditFixture(tracks, albums, artists, playlists, history, tracks.first(), sampleLyrics)
    }
}
