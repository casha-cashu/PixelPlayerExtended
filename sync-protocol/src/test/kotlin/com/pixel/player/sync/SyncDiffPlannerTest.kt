package com.pixel.player.sync

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncDiffPlannerTest {

    private val phone = SyncDeviceInfo("android-1", "Phone", SyncDevicePlatform.ANDROID, "1.1.0")
    private val pc = SyncDeviceInfo("linux-1", "Linux PC", SyncDevicePlatform.LINUX, "1.1.0")

    private fun track(key: String, hash: String, updatedAt: Long) = SyncedTrackMeta(
        trackKey = key,
        relativePath = "$key.flac",
        sha256 = hash,
        fileSize = 1000L,
        modifiedAtMs = updatedAt,
        title = key,
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        updatedAtMs = updatedAt
    )

    @Test
    fun `skips duplicate files with identical sha256 even when paths differ`() {
        val local = SyncManifest(
            device = pc,
            generatedAtMs = 100,
            tracks = listOf(track("song-local", "abc123", 10))
        )
        val remote = SyncManifest(
            device = phone,
            generatedAtMs = 100,
            tracks = listOf(track("song-remote", "abc123", 20))
        )

        val plan = SyncDiffPlanner.plan(local, remote)
        assertTrue(plan.tracksToPull.isEmpty())
        assertTrue(plan.tracksToPush.isEmpty())
        assertTrue(plan.isEmpty)
    }

    @Test
    fun `pulls newer tracks lyrics playlists and handoff while pushing local additions`() {
        val local = SyncManifest(
            device = pc,
            generatedAtMs = 500,
            tracks = listOf(track("pc-only", "h1", 100)),
            lyrics = listOf(SyncedLyricsRecord("t1", "old", "LRCLIB", 0, 100)),
            favorites = listOf(SyncedFavorite("t2", true, 300)),
            playHistory = listOf(SyncedPlayEvent("e1", "t1", 100, 1000)),
            settings = SyncedSettings(geminiModel = "gemini-3.8-flash", updatedAtMs = 100),
            handoff = PlaybackHandoffState("t1", listOf("t1"), 5000, false, false, "OFF", 200, "Linux PC")
        )
        val remote = SyncManifest(
            device = phone,
            generatedAtMs = 500,
            tracks = listOf(track("phone-only", "h2", 150)),
            lyrics = listOf(SyncedLyricsRecord("t1", "new-word-synced", "Better Lyrics", 50, 400)),
            favorites = listOf(SyncedFavorite("t2", false, 100)),
            playHistory = listOf(SyncedPlayEvent("e2", "t2", 200, 2000)),
            settings = SyncedSettings(geminiModel = "gemini-4-hydrogen", updatedAtMs = 450),
            handoff = PlaybackHandoffState("t2", listOf("t2"), 42_000, true, false, "ALL", 450, "Phone")
        )

        val plan = SyncDiffPlanner.plan(local, remote)
        assertEquals(listOf("phone-only"), plan.tracksToPull.map { it.trackKey })
        assertEquals(listOf("pc-only"), plan.tracksToPush.map { it.trackKey })
        assertEquals(listOf("t1"), plan.lyricsToPull.map { it.trackKey })
        assertTrue(plan.lyricsToPush.isEmpty())
        assertEquals(listOf("t2"), plan.favoritesToPush.map { it.trackKey })
        assertEquals(listOf("e2"), plan.historyToPull.map { it.eventId })
        assertEquals(listOf("e1"), plan.historyToPush.map { it.eventId })
        assertTrue(plan.pullSettings)
        assertFalse(plan.pushSettings)
        assertTrue(plan.pullHandoff)
        assertFalse(plan.pushHandoff)
    }

    @Test
    fun `tombstones respect safe delete flag`() {
        val local = SyncManifest(
            device = pc,
            generatedAtMs = 500,
            tracks = listOf(track("gone-on-phone", "h1", 100))
        )
        val remote = SyncManifest(
            device = phone,
            generatedAtMs = 500,
            tombstones = listOf(SyncTombstone(SyncEntityType.TRACK, "gone-on-phone", 300))
        )

        val safePlan = SyncDiffPlanner.plan(local, remote, allowRemoteDeletes = false)
        assertTrue(safePlan.tracksToDeleteLocally.isEmpty())
        assertTrue(safePlan.tracksToPush.isEmpty())

        val deletePlan = SyncDiffPlanner.plan(local, remote, allowRemoteDeletes = true)
        assertEquals(listOf("gone-on-phone"), deletePlan.tracksToDeleteLocally)
    }
}
