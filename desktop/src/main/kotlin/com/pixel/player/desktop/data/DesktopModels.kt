package com.pixel.player.desktop.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
data class DesktopTrack(
    val id: String,
    val filePath: String,
    val relativePath: String,
    val sha256: String,
    val fileSize: Long,
    val modifiedAtMs: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String,
    val genre: String,
    val year: Int,
    val trackNumber: Int,
    val discNumber: Int,
    val durationMs: Long,
    val bitrateKbps: Int,
    val sampleRateHz: Int,
    val bitDepth: Int,
    val format: String,
    val artPath: String?,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAtMs: Long = 0L
) {
    val qualityBadge: String
        get() {
            val fmt = format.uppercase()
            val khz = when {
                sampleRateHz <= 0 -> null
                sampleRateHz % 1000 == 0 -> "${sampleRateHz / 1000}"
                else -> String.format(java.util.Locale.ROOT, "%.1f", sampleRateHz / 1000.0)
            }
            return when {
                fmt in LOSSLESS_FORMATS && bitDepth > 0 && khz != null -> "$fmt $bitDepth/$khz"
                fmt in LOSSLESS_FORMATS && khz != null -> "$fmt $khz kHz"
                bitrateKbps > 0 -> "$fmt $bitrateKbps kbps"
                else -> fmt.ifBlank { "AUDIO" }
            }
        }

    val isHiRes: Boolean
        get() = bitDepth > 16 || sampleRateHz > 48_000

    companion object {
        private val LOSSLESS_FORMATS = setOf("FLAC", "WAV", "ALAC", "AIFF", "APE", "WV", "DSF", "DFF")
    }
}

@Immutable
data class DesktopAlbum(
    val key: String,
    val name: String,
    val artist: String,
    val year: Int,
    val artPath: String?,
    val trackCount: Int,
    val totalDurationMs: Long
)

@Immutable
data class DesktopArtist(
    val name: String,
    val trackCount: Int,
    val albumCount: Int,
    val artPath: String?
)

@Immutable
data class DesktopPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<String>,
    val updatedAtMs: Long
)

@Immutable
data class PlayHistoryEntry(
    val eventId: String,
    val trackId: String,
    val title: String,
    val artist: String,
    val artPath: String?,
    val playedAtMs: Long,
    val durationPlayedMs: Long
)

@Serializable
enum class RepeatMode {
    OFF,
    ALL,
    ONE
}

@Serializable
enum class ThemeMode {
    DARK,
    LIGHT,
    AMOLED
}

@Serializable
data class EqualizerState(
    val enabled: Boolean = false,
    val preampDb: Float = 0f,
    val presetName: String = "Flat",
    val bandsDb: List<Float> = List(10) { 0f }
) {
    companion object {
        val FREQUENCIES_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
        val LABELS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
        val PRESETS: Map<String, List<Float>> = linkedMapOf(
            "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Bass Boost" to listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 1f, 2f),
            "Rock" to listOf(4f, 3f, 1f, -1f, -1f, 1f, 3f, 4f, 4f, 3f),
            "Pop" to listOf(-1f, 1f, 3f, 4f, 3f, 0f, -1f, -1f, 1f, 2f),
            "Electronic" to listOf(5f, 4f, 1f, 0f, -2f, 1f, 0f, 2f, 4f, 5f),
            "Vocal" to listOf(-2f, -2f, -1f, 1f, 4f, 4f, 3f, 1f, 0f, -1f),
            "Acoustic" to listOf(3f, 2f, 1f, 1f, 2f, 1f, 2f, 3f, 2f, 1f),
            "Classical" to listOf(3f, 2f, 1f, 0f, 0f, 0f, -1f, 1f, 2f, 3f)
        )
    }
}

@Serializable
data class DesktopSettings(
    val musicFolders: List<String> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicPalette: Boolean = true,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1f,
    val showTranslation: Boolean = true,
    val showRomanization: Boolean = true,
    val showBackgroundVocals: Boolean = true,
    val lyricsBlurEnabled: Boolean = false,
    val lyricsBlurStrength: Float = 2.0f,
    val lyricsFontSizeSp: Float = 26f,
    val lyricsAlignment: String = "center",
    val enabledLyricsProviders: Set<String> = setOf(
        "lrclib", "better_lyrics", "lyricsplus", "binimum", "lrcmux", "paxsenix"
    ),
    val geminiApiKey: String = "",
    val geminiModel: String = "gemini-3.8-flash",
    val geminiThinkingLevel: String = "MINIMAL",
    val geminiTargetLanguage: String = "Russian",
    val geminiGoogleSearch: Boolean = false,
    val geminiSendAudio: Boolean = false,
    val syncAllowRemoteDeletes: Boolean = false,
    val syncDeviceName: String = defaultHostName(),
    val equalizer: EqualizerState = EqualizerState(),
    val updatedAtMs: Long = 0L
)

private fun defaultHostName(): String =
    runCatching { java.net.InetAddress.getLocalHost().hostName }.getOrDefault("Linux PC")

object DesktopPaths {
    val dataDir: java.io.File by lazy {
        val xdg = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
        val base = if (xdg != null) java.io.File(xdg) else java.io.File(System.getProperty("user.home"), ".local/share")
        java.io.File(base, "pixelplayer-extended").apply { mkdirs() }
    }

    val cacheDir: java.io.File by lazy {
        val xdg = System.getenv("XDG_CACHE_HOME")?.takeIf { it.isNotBlank() }
        val base = if (xdg != null) java.io.File(xdg) else java.io.File(System.getProperty("user.home"), ".cache")
        java.io.File(base, "pixelplayer-extended").apply { mkdirs() }
    }

    val artCacheDir: java.io.File by lazy {
        java.io.File(cacheDir, "art").apply { mkdirs() }
    }

    val dbFile: java.io.File by lazy {
        java.io.File(dataDir, "pixelplayer.db")
    }

    val defaultMusicDir: java.io.File by lazy {
        val home = System.getProperty("user.home")
        val pixelLib = java.io.File(home, "Music/PixelLibrary")
        if (pixelLib.isDirectory) pixelLib else java.io.File(home, "Music")
    }
}
