package com.pixel.player.desktop.data

import com.pixel.player.sync.PlaybackHandoffState
import com.pixel.player.sync.SyncDeviceInfo
import com.pixel.player.sync.SyncDevicePlatform
import com.pixel.player.sync.SyncEntityType
import com.pixel.player.sync.SyncManifest
import com.pixel.player.sync.SyncTombstone
import com.pixel.player.sync.SyncedFavorite
import com.pixel.player.sync.SyncedLyricsRecord
import com.pixel.player.sync.SyncedPlayEvent
import com.pixel.player.sync.SyncedPlaylist
import com.pixel.player.sync.SyncedSettings
import com.pixel.player.sync.SyncedTrackMeta
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.Closeable
import java.io.File
import java.sql.Connection
import java.sql.DriverManager
import java.util.UUID

data class StoredLyrics(
    val trackId: String,
    val rawContent: String,
    val provider: String?,
    val syncOffsetMs: Int,
    val userEdited: Boolean,
    val updatedAtMs: Long
)

class DesktopDatabase(
    val dbFile: File = DesktopPaths.dbFile
) : Closeable {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val lock = Any()
    private val connection: Connection

    init {
        dbFile.parentFile?.mkdirs()
        connection = DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}")
        connection.createStatement().use { stmt ->
            stmt.execute("PRAGMA journal_mode=WAL;")
            stmt.execute("PRAGMA synchronous=NORMAL;")
            stmt.execute("PRAGMA foreign_keys=ON;")
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS tracks (
                    id TEXT PRIMARY KEY,
                    file_path TEXT NOT NULL UNIQUE,
                    relative_path TEXT NOT NULL,
                    sha256 TEXT NOT NULL,
                    file_size INTEGER NOT NULL,
                    modified_at_ms INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    artist TEXT NOT NULL,
                    album TEXT NOT NULL,
                    album_artist TEXT NOT NULL,
                    genre TEXT NOT NULL,
                    year INTEGER NOT NULL,
                    track_number INTEGER NOT NULL,
                    disc_number INTEGER NOT NULL,
                    duration_ms INTEGER NOT NULL,
                    bitrate_kbps INTEGER NOT NULL,
                    sample_rate_hz INTEGER NOT NULL,
                    bit_depth INTEGER NOT NULL,
                    format TEXT NOT NULL,
                    art_path TEXT,
                    updated_at_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS lyrics (
                    track_id TEXT PRIMARY KEY,
                    raw_content TEXT NOT NULL,
                    provider TEXT,
                    sync_offset_ms INTEGER NOT NULL DEFAULT 0,
                    user_edited INTEGER NOT NULL DEFAULT 0,
                    updated_at_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS favorites (
                    track_id TEXT PRIMARY KEY,
                    is_favorite INTEGER NOT NULL,
                    updated_at_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS playlists (
                    id TEXT PRIMARY KEY,
                    name TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS playlist_tracks (
                    playlist_id TEXT NOT NULL,
                    position INTEGER NOT NULL,
                    track_id TEXT NOT NULL,
                    PRIMARY KEY (playlist_id, position),
                    FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS play_history (
                    event_id TEXT PRIMARY KEY,
                    track_id TEXT NOT NULL,
                    played_at_ms INTEGER NOT NULL,
                    duration_played_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS waveforms (
                    track_id TEXT PRIMARY KEY,
                    peaks_json TEXT NOT NULL,
                    updated_at_ms INTEGER NOT NULL
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS settings (
                    key TEXT PRIMARY KEY,
                    value TEXT NOT NULL
                )
                """.trimIndent()
            )
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS tombstones (
                    entity_type TEXT NOT NULL,
                    entity_key TEXT NOT NULL,
                    deleted_at_ms INTEGER NOT NULL,
                    PRIMARY KEY (entity_type, entity_key)
                )
                """.trimIndent()
            )
        }
    }

    fun getSetting(key: String): String? = synchronized(lock) {
        connection.prepareStatement("SELECT value FROM settings WHERE key = ?").use { ps ->
            ps.setString(1, key)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
        }
    }

    fun putSetting(key: String, value: String) = synchronized(lock) {
        connection.prepareStatement(
            "INSERT INTO settings(key, value) VALUES(?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value"
        ).use { ps ->
            ps.setString(1, key)
            ps.setString(2, value)
            ps.executeUpdate()
        }
    }

    fun loadSettings(): DesktopSettings {
        val raw = getSetting("desktop_settings")
        val parsed = raw?.let { runCatching { json.decodeFromString<DesktopSettings>(it) }.getOrNull() }
            ?: DesktopSettings()
        return if (parsed.musicFolders.isEmpty()) {
            parsed.copy(musicFolders = listOf(DesktopPaths.defaultMusicDir.absolutePath))
        } else {
            parsed
        }
    }

    fun saveSettings(settings: DesktopSettings) {
        val stamped = settings.copy(updatedAtMs = System.currentTimeMillis())
        putSetting("desktop_settings", json.encodeToString(stamped))
    }

    fun deviceId(): String {
        getSetting("device_id")?.let { return it }
        val generated = "linux-${UUID.randomUUID().toString().take(8)}"
        putSetting("device_id", generated)
        return generated
    }

    fun upsertTracks(tracks: List<DesktopTrack>) = synchronized(lock) {
        val now = System.currentTimeMillis()
        connection.autoCommit = false
        try {
            connection.prepareStatement(
                """
                INSERT INTO tracks(
                    id, file_path, relative_path, sha256, file_size, modified_at_ms,
                    title, artist, album, album_artist, genre, year, track_number, disc_number,
                    duration_ms, bitrate_kbps, sample_rate_hz, bit_depth, format, art_path, updated_at_ms
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(file_path) DO UPDATE SET
                    id = excluded.id,
                    relative_path = excluded.relative_path,
                    sha256 = excluded.sha256,
                    file_size = excluded.file_size,
                    modified_at_ms = excluded.modified_at_ms,
                    title = excluded.title,
                    artist = excluded.artist,
                    album = excluded.album,
                    album_artist = excluded.album_artist,
                    genre = excluded.genre,
                    year = excluded.year,
                    track_number = excluded.track_number,
                    disc_number = excluded.disc_number,
                    duration_ms = excluded.duration_ms,
                    bitrate_kbps = excluded.bitrate_kbps,
                    sample_rate_hz = excluded.sample_rate_hz,
                    bit_depth = excluded.bit_depth,
                    format = excluded.format,
                    art_path = excluded.art_path,
                    updated_at_ms = excluded.updated_at_ms
                """.trimIndent()
            ).use { ps ->
                for (t in tracks) {
                    ps.setString(1, t.id)
                    ps.setString(2, t.filePath)
                    ps.setString(3, t.relativePath)
                    ps.setString(4, t.sha256)
                    ps.setLong(5, t.fileSize)
                    ps.setLong(6, t.modifiedAtMs)
                    ps.setString(7, t.title)
                    ps.setString(8, t.artist)
                    ps.setString(9, t.album)
                    ps.setString(10, t.albumArtist)
                    ps.setString(11, t.genre)
                    ps.setInt(12, t.year)
                    ps.setInt(13, t.trackNumber)
                    ps.setInt(14, t.discNumber)
                    ps.setLong(15, t.durationMs)
                    ps.setInt(16, t.bitrateKbps)
                    ps.setInt(17, t.sampleRateHz)
                    ps.setInt(18, t.bitDepth)
                    ps.setString(19, t.format)
                    ps.setString(20, t.artPath)
                    ps.setLong(21, now)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
            connection.commit()
        } catch (t: Throwable) {
            runCatching { connection.rollback() }
            throw t
        } finally {
            connection.autoCommit = true
        }
    }

    fun removeMissingTracks(validPaths: Set<String>) = synchronized(lock) {
        val existing = mutableListOf<Pair<String, String>>()
        connection.createStatement().use { stmt ->
            stmt.executeQuery("SELECT id, file_path FROM tracks").use { rs ->
                while (rs.next()) {
                    existing += rs.getString(1) to rs.getString(2)
                }
            }
        }
        val toRemove = existing.filter { it.second !in validPaths }
        if (toRemove.isEmpty()) return@synchronized
        val now = System.currentTimeMillis()
        connection.autoCommit = false
        try {
            connection.prepareStatement("DELETE FROM tracks WHERE file_path = ?").use { ps ->
                toRemove.forEach { (_, path) ->
                    ps.setString(1, path)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
            connection.prepareStatement(
                "INSERT INTO tombstones(entity_type, entity_key, deleted_at_ms) VALUES(?, ?, ?) " +
                    "ON CONFLICT(entity_type, entity_key) DO UPDATE SET deleted_at_ms = excluded.deleted_at_ms"
            ).use { ps ->
                toRemove.forEach { (id, _) ->
                    ps.setString(1, SyncEntityType.TRACK.name)
                    ps.setString(2, id)
                    ps.setLong(3, now)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
            connection.commit()
        } catch (t: Throwable) {
            runCatching { connection.rollback() }
            throw t
        } finally {
            connection.autoCommit = true
        }
    }

    fun getAllTracks(): List<DesktopTrack> = synchronized(lock) {
        val sql = """
            SELECT t.id, t.file_path, t.relative_path, t.sha256, t.file_size, t.modified_at_ms,
                   t.title, t.artist, t.album, t.album_artist, t.genre, t.year, t.track_number, t.disc_number,
                   t.duration_ms, t.bitrate_kbps, t.sample_rate_hz, t.bit_depth, t.format, t.art_path,
                   COALESCE(f.is_favorite, 0) AS is_fav,
                   COALESCE(h.play_count, 0) AS play_count,
                   COALESCE(h.last_played, 0) AS last_played
            FROM tracks t
            LEFT JOIN favorites f ON f.track_id = t.id
            LEFT JOIN (
                SELECT track_id, COUNT(*) AS play_count, MAX(played_at_ms) AS last_played
                FROM play_history
                GROUP BY track_id
            ) h ON h.track_id = t.id
            ORDER BY LOWER(t.artist), LOWER(t.album), t.disc_number, t.track_number, LOWER(t.title)
        """.trimIndent()
        buildList {
            connection.createStatement().use { stmt ->
                stmt.executeQuery(sql).use { rs ->
                    while (rs.next()) {
                        add(
                            DesktopTrack(
                                id = rs.getString("id"),
                                filePath = rs.getString("file_path"),
                                relativePath = rs.getString("relative_path"),
                                sha256 = rs.getString("sha256"),
                                fileSize = rs.getLong("file_size"),
                                modifiedAtMs = rs.getLong("modified_at_ms"),
                                title = rs.getString("title"),
                                artist = rs.getString("artist"),
                                album = rs.getString("album"),
                                albumArtist = rs.getString("album_artist"),
                                genre = rs.getString("genre"),
                                year = rs.getInt("year"),
                                trackNumber = rs.getInt("track_number"),
                                discNumber = rs.getInt("disc_number"),
                                durationMs = rs.getLong("duration_ms"),
                                bitrateKbps = rs.getInt("bitrate_kbps"),
                                sampleRateHz = rs.getInt("sample_rate_hz"),
                                bitDepth = rs.getInt("bit_depth"),
                                format = rs.getString("format"),
                                artPath = rs.getString("art_path"),
                                isFavorite = rs.getInt("is_fav") != 0,
                                playCount = rs.getInt("play_count"),
                                lastPlayedAtMs = rs.getLong("last_played")
                            )
                        )
                    }
                }
            }
        }
    }

    fun getLyrics(trackId: String): StoredLyrics? = synchronized(lock) {
        connection.prepareStatement(
            "SELECT track_id, raw_content, provider, sync_offset_ms, user_edited, updated_at_ms FROM lyrics WHERE track_id = ?"
        ).use { ps ->
            ps.setString(1, trackId)
            ps.executeQuery().use { rs ->
                if (!rs.next()) return null
                StoredLyrics(
                    trackId = rs.getString(1),
                    rawContent = rs.getString(2),
                    provider = rs.getString(3),
                    syncOffsetMs = rs.getInt(4),
                    userEdited = rs.getInt(5) != 0,
                    updatedAtMs = rs.getLong(6)
                )
            }
        }
    }

    fun saveLyrics(
        trackId: String,
        rawContent: String,
        provider: String?,
        syncOffsetMs: Int = 0,
        userEdited: Boolean = true
    ) = synchronized(lock) {
        val now = System.currentTimeMillis()
        connection.prepareStatement(
            """
            INSERT INTO lyrics(track_id, raw_content, provider, sync_offset_ms, user_edited, updated_at_ms)
            VALUES (?, ?, ?, ?, ?, ?)
            ON CONFLICT(track_id) DO UPDATE SET
                raw_content = excluded.raw_content,
                provider = excluded.provider,
                sync_offset_ms = excluded.sync_offset_ms,
                user_edited = excluded.user_edited,
                updated_at_ms = excluded.updated_at_ms
            """.trimIndent()
        ).use { ps ->
            ps.setString(1, trackId)
            ps.setString(2, rawContent)
            ps.setString(3, provider)
            ps.setInt(4, syncOffsetMs)
            ps.setInt(5, if (userEdited) 1 else 0)
            ps.setLong(6, now)
            ps.executeUpdate()
        }
    }

    fun updateLyricsOffset(trackId: String, offsetMs: Int) = synchronized(lock) {
        connection.prepareStatement(
            "UPDATE lyrics SET sync_offset_ms = ?, updated_at_ms = ? WHERE track_id = ?"
        ).use { ps ->
            ps.setInt(1, offsetMs)
            ps.setLong(2, System.currentTimeMillis())
            ps.setString(3, trackId)
            ps.executeUpdate()
        }
    }

    fun deleteLyrics(trackId: String) = synchronized(lock) {
        connection.prepareStatement("DELETE FROM lyrics WHERE track_id = ?").use { ps ->
            ps.setString(1, trackId)
            ps.executeUpdate()
        }
    }

    fun setFavorite(trackId: String, isFavorite: Boolean) = synchronized(lock) {
        connection.prepareStatement(
            """
            INSERT INTO favorites(track_id, is_favorite, updated_at_ms)
            VALUES (?, ?, ?)
            ON CONFLICT(track_id) DO UPDATE SET
                is_favorite = excluded.is_favorite,
                updated_at_ms = excluded.updated_at_ms
            """.trimIndent()
        ).use { ps ->
            ps.setString(1, trackId)
            ps.setInt(2, if (isFavorite) 1 else 0)
            ps.setLong(3, System.currentTimeMillis())
            ps.executeUpdate()
        }
    }

    fun getPlaylists(): List<DesktopPlaylist> = synchronized(lock) {
        val headers = mutableListOf<Triple<String, String, Long>>()
        connection.createStatement().use { stmt ->
            stmt.executeQuery("SELECT id, name, updated_at_ms FROM playlists ORDER BY LOWER(name)").use { rs ->
                while (rs.next()) {
                    headers += Triple(rs.getString(1), rs.getString(2), rs.getLong(3))
                }
            }
        }
        headers.map { (id, name, updatedAt) ->
            val trackIds = mutableListOf<String>()
            connection.prepareStatement(
                "SELECT track_id FROM playlist_tracks WHERE playlist_id = ? ORDER BY position"
            ).use { ps ->
                ps.setString(1, id)
                ps.executeQuery().use { rs ->
                    while (rs.next()) trackIds += rs.getString(1)
                }
            }
            DesktopPlaylist(id = id, name = name, trackIds = trackIds, updatedAtMs = updatedAt)
        }
    }

    fun createPlaylist(name: String): DesktopPlaylist {
        val id = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        synchronized(lock) {
            connection.prepareStatement("INSERT INTO playlists(id, name, updated_at_ms) VALUES(?, ?, ?)").use { ps ->
                ps.setString(1, id)
                ps.setString(2, name.trim().ifEmpty { "New Playlist" })
                ps.setLong(3, now)
                ps.executeUpdate()
            }
        }
        return DesktopPlaylist(id = id, name = name.trim().ifEmpty { "New Playlist" }, trackIds = emptyList(), updatedAtMs = now)
    }

    fun renamePlaylist(id: String, name: String) = synchronized(lock) {
        connection.prepareStatement("UPDATE playlists SET name = ?, updated_at_ms = ? WHERE id = ?").use { ps ->
            ps.setString(1, name.trim())
            ps.setLong(2, System.currentTimeMillis())
            ps.setString(3, id)
            ps.executeUpdate()
        }
    }

    fun deletePlaylist(id: String) = synchronized(lock) {
        val now = System.currentTimeMillis()
        connection.prepareStatement("DELETE FROM playlists WHERE id = ?").use { ps ->
            ps.setString(1, id)
            ps.executeUpdate()
        }
        connection.prepareStatement(
            "INSERT INTO tombstones(entity_type, entity_key, deleted_at_ms) VALUES(?, ?, ?) " +
                "ON CONFLICT(entity_type, entity_key) DO UPDATE SET deleted_at_ms = excluded.deleted_at_ms"
        ).use { ps ->
            ps.setString(1, SyncEntityType.PLAYLIST.name)
            ps.setString(2, id)
            ps.setLong(3, now)
            ps.executeUpdate()
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) = synchronized(lock) {
        val nextPos = connection.prepareStatement(
            "SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_tracks WHERE playlist_id = ?"
        ).use { ps ->
            ps.setString(1, playlistId)
            ps.executeQuery().use { rs -> if (rs.next()) rs.getInt(1) else 0 }
        }
        connection.prepareStatement(
            "INSERT INTO playlist_tracks(playlist_id, position, track_id) VALUES(?, ?, ?)"
        ).use { ps ->
            ps.setString(1, playlistId)
            ps.setInt(2, nextPos)
            ps.setString(3, trackId)
            ps.executeUpdate()
        }
        connection.prepareStatement("UPDATE playlists SET updated_at_ms = ? WHERE id = ?").use { ps ->
            ps.setLong(1, System.currentTimeMillis())
            ps.setString(2, playlistId)
            ps.executeUpdate()
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, position: Int) = synchronized(lock) {
        val remaining = mutableListOf<String>()
        connection.prepareStatement(
            "SELECT position, track_id FROM playlist_tracks WHERE playlist_id = ? ORDER BY position"
        ).use { ps ->
            ps.setString(1, playlistId)
            ps.executeQuery().use { rs ->
                while (rs.next()) {
                    if (rs.getInt(1) != position) remaining += rs.getString(2)
                }
            }
        }
        connection.prepareStatement("DELETE FROM playlist_tracks WHERE playlist_id = ?").use { ps ->
            ps.setString(1, playlistId)
            ps.executeUpdate()
        }
        connection.prepareStatement(
            "INSERT INTO playlist_tracks(playlist_id, position, track_id) VALUES(?, ?, ?)"
        ).use { ps ->
            remaining.forEachIndexed { idx, trackId ->
                ps.setString(1, playlistId)
                ps.setInt(2, idx)
                ps.setString(3, trackId)
                ps.addBatch()
            }
            ps.executeBatch()
        }
        connection.prepareStatement("UPDATE playlists SET updated_at_ms = ? WHERE id = ?").use { ps ->
            ps.setLong(1, System.currentTimeMillis())
            ps.setString(2, playlistId)
            ps.executeUpdate()
        }
    }

    fun recordPlay(trackId: String, durationPlayedMs: Long) = synchronized(lock) {
        connection.prepareStatement(
            "INSERT INTO play_history(event_id, track_id, played_at_ms, duration_played_ms) VALUES(?, ?, ?, ?)"
        ).use { ps ->
            ps.setString(1, UUID.randomUUID().toString())
            ps.setString(2, trackId)
            ps.setLong(3, System.currentTimeMillis())
            ps.setLong(4, durationPlayedMs.coerceAtLeast(0L))
            ps.executeUpdate()
        }
    }

    fun getRecentHistory(limit: Int = 50): List<PlayHistoryEntry> = synchronized(lock) {
        val sql = """
            SELECT h.event_id, h.track_id, COALESCE(t.title, h.track_id), COALESCE(t.artist, ''),
                   t.art_path, h.played_at_ms, h.duration_played_ms
            FROM play_history h
            LEFT JOIN tracks t ON t.id = h.track_id
            ORDER BY h.played_at_ms DESC
            LIMIT ?
        """.trimIndent()
        buildList {
            connection.prepareStatement(sql).use { ps ->
                ps.setInt(1, limit)
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        add(
                            PlayHistoryEntry(
                                eventId = rs.getString(1),
                                trackId = rs.getString(2),
                                title = rs.getString(3),
                                artist = rs.getString(4),
                                artPath = rs.getString(5),
                                playedAtMs = rs.getLong(6),
                                durationPlayedMs = rs.getLong(7)
                            )
                        )
                    }
                }
            }
        }
    }

    fun getWaveform(trackId: String): List<Float>? = synchronized(lock) {
        connection.prepareStatement("SELECT peaks_json FROM waveforms WHERE track_id = ?").use { ps ->
            ps.setString(1, trackId)
            ps.executeQuery().use { rs ->
                if (!rs.next()) return null
                runCatching { json.decodeFromString<List<Float>>(rs.getString(1)) }.getOrNull()
            }
        }
    }

    fun saveWaveform(trackId: String, peaks: List<Float>) = synchronized(lock) {
        connection.prepareStatement(
            """
            INSERT INTO waveforms(track_id, peaks_json, updated_at_ms) VALUES(?, ?, ?)
            ON CONFLICT(track_id) DO UPDATE SET peaks_json = excluded.peaks_json, updated_at_ms = excluded.updated_at_ms
            """.trimIndent()
        ).use { ps ->
            ps.setString(1, trackId)
            ps.setString(2, json.encodeToString(peaks))
            ps.setLong(3, System.currentTimeMillis())
            ps.executeUpdate()
        }
    }

    fun exportSyncManifest(
        settings: DesktopSettings,
        handoff: PlaybackHandoffState? = null
    ): SyncManifest = synchronized(lock) {
        val tracks = getAllTracks().map { t ->
            SyncedTrackMeta(
                trackKey = t.id,
                relativePath = t.relativePath,
                sha256 = t.sha256,
                fileSize = t.fileSize,
                modifiedAtMs = t.modifiedAtMs,
                title = t.title,
                artist = t.artist,
                album = t.album,
                durationMs = t.durationMs,
                updatedAtMs = t.modifiedAtMs
            )
        }
        val lyrics = buildList {
            connection.createStatement().use { stmt ->
                stmt.executeQuery(
                    "SELECT track_id, raw_content, provider, sync_offset_ms, updated_at_ms FROM lyrics"
                ).use { rs ->
                    while (rs.next()) {
                        add(
                            SyncedLyricsRecord(
                                trackKey = rs.getString(1),
                                rawLrc = rs.getString(2),
                                provider = rs.getString(3),
                                syncOffsetMs = rs.getInt(4),
                                updatedAtMs = rs.getLong(5)
                            )
                        )
                    }
                }
            }
        }
        val playlists = getPlaylists().map { pl ->
            SyncedPlaylist(id = pl.id, name = pl.name, trackKeys = pl.trackIds, updatedAtMs = pl.updatedAtMs)
        }
        val favorites = buildList {
            connection.createStatement().use { stmt ->
                stmt.executeQuery("SELECT track_id, is_favorite, updated_at_ms FROM favorites").use { rs ->
                    while (rs.next()) {
                        add(SyncedFavorite(rs.getString(1), rs.getInt(2) != 0, rs.getLong(3)))
                    }
                }
            }
        }
        val history = buildList {
            connection.createStatement().use { stmt ->
                stmt.executeQuery(
                    "SELECT event_id, track_id, played_at_ms, duration_played_ms FROM play_history"
                ).use { rs ->
                    while (rs.next()) {
                        add(SyncedPlayEvent(rs.getString(1), rs.getString(2), rs.getLong(3), rs.getLong(4)))
                    }
                }
            }
        }
        val tombstones = buildList {
            connection.createStatement().use { stmt ->
                stmt.executeQuery("SELECT entity_type, entity_key, deleted_at_ms FROM tombstones").use { rs ->
                    while (rs.next()) {
                        val type = runCatching { SyncEntityType.valueOf(rs.getString(1)) }.getOrNull() ?: continue
                        add(SyncTombstone(type, rs.getString(2), rs.getLong(3)))
                    }
                }
            }
        }
        SyncManifest(
            device = SyncDeviceInfo(
                deviceId = deviceId(),
                displayName = settings.syncDeviceName,
                platform = SyncDevicePlatform.LINUX,
                appVersion = "1.1.0"
            ),
            generatedAtMs = System.currentTimeMillis(),
            tracks = tracks,
            lyrics = lyrics,
            playlists = playlists,
            favorites = favorites,
            playHistory = history,
            settings = SyncedSettings(
                geminiModel = settings.geminiModel,
                geminiThinkingLevel = settings.geminiThinkingLevel,
                geminiTargetLanguage = settings.geminiTargetLanguage,
                geminiGoogleSearch = settings.geminiGoogleSearch,
                geminiSendAudio = settings.geminiSendAudio,
                enabledLyricsProviders = settings.enabledLyricsProviders,
                updatedAtMs = settings.updatedAtMs
            ),
            handoff = handoff,
            tombstones = tombstones
        )
    }

    override fun close() {
        synchronized(lock) {
            runCatching { connection.close() }
        }
    }
}
