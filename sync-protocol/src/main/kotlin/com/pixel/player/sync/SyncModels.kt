package com.pixel.player.sync

import kotlinx.serialization.Serializable

const val SYNC_PROTOCOL_VERSION = 1
const val SYNC_MDNS_SERVICE_TYPE = "_pixelplayer-sync._tcp.local."

@Serializable
enum class SyncDevicePlatform {
    ANDROID,
    LINUX,
    WINDOWS,
    MACOS
}

@Serializable
data class SyncDeviceInfo(
    val deviceId: String,
    val displayName: String,
    val platform: SyncDevicePlatform,
    val appVersion: String,
    val protocolVersion: Int = SYNC_PROTOCOL_VERSION,
    val host: String? = null,
    val port: Int? = null
)

@Serializable
data class SyncPairingChallenge(
    val device: SyncDeviceInfo,
    val pin: String,
    val expiresAtMs: Long
)

@Serializable
data class SyncPairingToken(
    val peerDeviceId: String,
    val peerName: String,
    val token: String,
    val pairedAtMs: Long
)

@Serializable
data class SyncedTrackMeta(
    val trackKey: String,
    val relativePath: String,
    val sha256: String,
    val fileSize: Long,
    val modifiedAtMs: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val updatedAtMs: Long
)

@Serializable
data class SyncedLyricsRecord(
    val trackKey: String,
    val rawLrc: String,
    val provider: String? = null,
    val syncOffsetMs: Int = 0,
    val updatedAtMs: Long
)

@Serializable
data class SyncedPlaylist(
    val id: String,
    val name: String,
    val trackKeys: List<String>,
    val updatedAtMs: Long
)

@Serializable
data class SyncedFavorite(
    val trackKey: String,
    val isFavorite: Boolean,
    val updatedAtMs: Long
)

@Serializable
data class SyncedPlayEvent(
    val eventId: String,
    val trackKey: String,
    val playedAtMs: Long,
    val durationPlayedMs: Long
)

@Serializable
data class SyncedSettings(
    val geminiModel: String = "gemini-3.8-flash",
    val geminiThinkingLevel: String = "MINIMAL",
    val geminiTargetLanguage: String = "",
    val geminiGoogleSearch: Boolean = false,
    val geminiSendAudio: Boolean = false,
    val enabledLyricsProviders: Set<String> = emptySet(),
    val updatedAtMs: Long = 0L
)

@Serializable
data class PlaybackHandoffState(
    val trackKey: String?,
    val queueTrackKeys: List<String>,
    val positionMs: Long,
    val isPlaying: Boolean,
    val shuffleEnabled: Boolean,
    val repeatMode: String,
    val updatedAtMs: Long,
    val deviceName: String
)

@Serializable
enum class SyncEntityType {
    TRACK,
    LYRICS,
    PLAYLIST,
    FAVORITE
}

@Serializable
data class SyncTombstone(
    val entityType: SyncEntityType,
    val key: String,
    val deletedAtMs: Long
)

@Serializable
data class SyncManifest(
    val device: SyncDeviceInfo,
    val generatedAtMs: Long,
    val tracks: List<SyncedTrackMeta> = emptyList(),
    val lyrics: List<SyncedLyricsRecord> = emptyList(),
    val playlists: List<SyncedPlaylist> = emptyList(),
    val favorites: List<SyncedFavorite> = emptyList(),
    val playHistory: List<SyncedPlayEvent> = emptyList(),
    val settings: SyncedSettings? = null,
    val handoff: PlaybackHandoffState? = null,
    val tombstones: List<SyncTombstone> = emptyList()
)

@Serializable
data class SyncPlan(
    val tracksToPull: List<SyncedTrackMeta> = emptyList(),
    val tracksToPush: List<SyncedTrackMeta> = emptyList(),
    val tracksToDeleteLocally: List<String> = emptyList(),
    val tracksToDeleteRemotely: List<String> = emptyList(),
    val lyricsToPull: List<SyncedLyricsRecord> = emptyList(),
    val lyricsToPush: List<SyncedLyricsRecord> = emptyList(),
    val playlistsToPull: List<SyncedPlaylist> = emptyList(),
    val playlistsToPush: List<SyncedPlaylist> = emptyList(),
    val playlistsToDeleteLocally: List<String> = emptyList(),
    val playlistsToDeleteRemotely: List<String> = emptyList(),
    val favoritesToPull: List<SyncedFavorite> = emptyList(),
    val favoritesToPush: List<SyncedFavorite> = emptyList(),
    val historyToPull: List<SyncedPlayEvent> = emptyList(),
    val historyToPush: List<SyncedPlayEvent> = emptyList(),
    val pullSettings: Boolean = false,
    val pushSettings: Boolean = false,
    val pullHandoff: Boolean = false,
    val pushHandoff: Boolean = false
) {
    val isEmpty: Boolean
        get() = tracksToPull.isEmpty() &&
            tracksToPush.isEmpty() &&
            tracksToDeleteLocally.isEmpty() &&
            tracksToDeleteRemotely.isEmpty() &&
            lyricsToPull.isEmpty() &&
            lyricsToPush.isEmpty() &&
            playlistsToPull.isEmpty() &&
            playlistsToPush.isEmpty() &&
            playlistsToDeleteLocally.isEmpty() &&
            playlistsToDeleteRemotely.isEmpty() &&
            favoritesToPull.isEmpty() &&
            favoritesToPush.isEmpty() &&
            historyToPull.isEmpty() &&
            historyToPush.isEmpty() &&
            !pullSettings &&
            !pushSettings &&
            !pullHandoff &&
            !pushHandoff
}
