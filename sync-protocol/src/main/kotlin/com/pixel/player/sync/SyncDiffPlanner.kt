package com.pixel.player.sync

/**
 * Pure deterministic bidirectional diff planner shared between Android and Desktop.
 *
 * Conflict policy:
 * - Tracks are deduplicated by content [SyncedTrackMeta.sha256] first, then by [SyncedTrackMeta.trackKey].
 * - Lyrics, playlists, favorites, settings, and playback handoff use last-write-wins by `updatedAtMs`.
 * - Play history events are append-only unioned by `eventId`.
 * - Deletions only propagate when [allowRemoteDeletes] is explicitly enabled (safe default: `false`).
 */
object SyncDiffPlanner {

    fun plan(
        local: SyncManifest,
        remote: SyncManifest,
        allowRemoteDeletes: Boolean = false
    ): SyncPlan {
        val localTrackDeletes = local.tombstones
            .filter { it.entityType == SyncEntityType.TRACK }
            .associate { it.key to it.deletedAtMs }
        val remoteTrackDeletes = remote.tombstones
            .filter { it.entityType == SyncEntityType.TRACK }
            .associate { it.key to it.deletedAtMs }

        val localTracksByKey = local.tracks.associateBy { it.trackKey }
        val remoteTracksByKey = remote.tracks.associateBy { it.trackKey }
        val localHashes = local.tracks.mapTo(HashSet()) { it.sha256 }
        val remoteHashes = remote.tracks.mapTo(HashSet()) { it.sha256 }

        val tracksToPull = mutableListOf<SyncedTrackMeta>()
        val tracksToPush = mutableListOf<SyncedTrackMeta>()
        val tracksToDeleteLocally = mutableListOf<String>()
        val tracksToDeleteRemotely = mutableListOf<String>()

        for (rt in remote.tracks) {
            val lt = localTracksByKey[rt.trackKey]
            val localDeletedAt = localTrackDeletes[rt.trackKey]
            when {
                localDeletedAt != null && localDeletedAt >= rt.updatedAtMs -> {
                    if (allowRemoteDeletes) tracksToDeleteRemotely += rt.trackKey
                }
                lt == null && rt.sha256 !in localHashes -> tracksToPull += rt
                lt != null && lt.sha256 != rt.sha256 && rt.updatedAtMs > lt.updatedAtMs -> tracksToPull += rt
            }
        }
        for (lt in local.tracks) {
            val rt = remoteTracksByKey[lt.trackKey]
            val remoteDeletedAt = remoteTrackDeletes[lt.trackKey]
            when {
                remoteDeletedAt != null && remoteDeletedAt >= lt.updatedAtMs -> {
                    if (allowRemoteDeletes) tracksToDeleteLocally += lt.trackKey
                }
                rt == null && lt.sha256 !in remoteHashes -> tracksToPush += lt
                rt != null && rt.sha256 != lt.sha256 && lt.updatedAtMs > rt.updatedAtMs -> tracksToPush += lt
            }
        }

        val (lyricsToPull, lyricsToPush) = diffLastWriteWins(
            local = local.lyrics,
            remote = remote.lyrics,
            key = { it.trackKey },
            timestamp = { it.updatedAtMs }
        )

        val localPlDeletes = local.tombstones
            .filter { it.entityType == SyncEntityType.PLAYLIST }
            .associate { it.key to it.deletedAtMs }
        val remotePlDeletes = remote.tombstones
            .filter { it.entityType == SyncEntityType.PLAYLIST }
            .associate { it.key to it.deletedAtMs }

        val localPls = local.playlists.associateBy { it.id }
        val remotePls = remote.playlists.associateBy { it.id }
        val playlistsToPull = mutableListOf<SyncedPlaylist>()
        val playlistsToPush = mutableListOf<SyncedPlaylist>()
        val playlistsToDeleteLocally = mutableListOf<String>()
        val playlistsToDeleteRemotely = mutableListOf<String>()

        for (rp in remote.playlists) {
            val lp = localPls[rp.id]
            val localDeletedAt = localPlDeletes[rp.id]
            when {
                localDeletedAt != null && localDeletedAt >= rp.updatedAtMs -> {
                    if (allowRemoteDeletes) playlistsToDeleteRemotely += rp.id
                }
                lp == null || rp.updatedAtMs > lp.updatedAtMs -> playlistsToPull += rp
            }
        }
        for (lp in local.playlists) {
            val rp = remotePls[lp.id]
            val remoteDeletedAt = remotePlDeletes[lp.id]
            when {
                remoteDeletedAt != null && remoteDeletedAt >= lp.updatedAtMs -> {
                    if (allowRemoteDeletes) playlistsToDeleteLocally += lp.id
                }
                rp == null || lp.updatedAtMs > rp.updatedAtMs -> playlistsToPush += lp
            }
        }

        val (favoritesToPull, favoritesToPush) = diffLastWriteWins(
            local = local.favorites,
            remote = remote.favorites,
            key = { it.trackKey },
            timestamp = { it.updatedAtMs }
        )

        val localHistoryIds = local.playHistory.mapTo(HashSet()) { it.eventId }
        val remoteHistoryIds = remote.playHistory.mapTo(HashSet()) { it.eventId }
        val historyToPull = remote.playHistory.filter { it.eventId !in localHistoryIds }
        val historyToPush = local.playHistory.filter { it.eventId !in remoteHistoryIds }

        val localSettingsTs = local.settings?.updatedAtMs ?: -1L
        val remoteSettingsTs = remote.settings?.updatedAtMs ?: -1L
        val pullSettings = remote.settings != null && remoteSettingsTs > localSettingsTs
        val pushSettings = local.settings != null && localSettingsTs > remoteSettingsTs

        val localHandoffTs = local.handoff?.updatedAtMs ?: -1L
        val remoteHandoffTs = remote.handoff?.updatedAtMs ?: -1L
        val pullHandoff = remote.handoff != null && remoteHandoffTs > localHandoffTs
        val pushHandoff = local.handoff != null && localHandoffTs > remoteHandoffTs

        return SyncPlan(
            tracksToPull = tracksToPull.sortedBy { it.trackKey },
            tracksToPush = tracksToPush.sortedBy { it.trackKey },
            tracksToDeleteLocally = tracksToDeleteLocally.sorted(),
            tracksToDeleteRemotely = tracksToDeleteRemotely.sorted(),
            lyricsToPull = lyricsToPull.sortedBy { it.trackKey },
            lyricsToPush = lyricsToPush.sortedBy { it.trackKey },
            playlistsToPull = playlistsToPull.sortedBy { it.id },
            playlistsToPush = playlistsToPush.sortedBy { it.id },
            playlistsToDeleteLocally = playlistsToDeleteLocally.sorted(),
            playlistsToDeleteRemotely = playlistsToDeleteRemotely.sorted(),
            favoritesToPull = favoritesToPull.sortedBy { it.trackKey },
            favoritesToPush = favoritesToPush.sortedBy { it.trackKey },
            historyToPull = historyToPull.sortedBy { it.playedAtMs },
            historyToPush = historyToPush.sortedBy { it.playedAtMs },
            pullSettings = pullSettings,
            pushSettings = pushSettings,
            pullHandoff = pullHandoff,
            pushHandoff = pushHandoff
        )
    }

    private fun <T> diffLastWriteWins(
        local: List<T>,
        remote: List<T>,
        key: (T) -> String,
        timestamp: (T) -> Long
    ): Pair<List<T>, List<T>> {
        val localMap = local.associateBy(key)
        val remoteMap = remote.associateBy(key)
        val toPull = mutableListOf<T>()
        val toPush = mutableListOf<T>()

        for (item in remote) {
            val existing = localMap[key(item)]
            if (existing == null || timestamp(item) > timestamp(existing)) {
                toPull += item
            }
        }
        for (item in local) {
            val existing = remoteMap[key(item)]
            if (existing == null || timestamp(item) > timestamp(existing)) {
                toPush += item
            }
        }
        return toPull to toPush
    }
}
