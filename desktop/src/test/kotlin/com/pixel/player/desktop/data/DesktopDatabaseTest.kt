package com.pixel.player.desktop.data

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.nio.file.Files

class DesktopDatabaseTest {

    @Test
    fun `crud for tracks lyrics favorites playlists history and manifest export`() {
        val tempFile = Files.createTempFile("pixelplayer-test-", ".db").toFile()
        tempFile.delete()
        try {
            DesktopDatabase(tempFile).use { db ->
                val track = DesktopTrack(
                    id = "t1",
                    filePath = "/music/demo.flac",
                    relativePath = "demo.flac",
                    sha256 = "deadbeef",
                    fileSize = 12345L,
                    modifiedAtMs = 1000L,
                    title = "Poster Boy",
                    artist = "2hollis",
                    album = "2",
                    albumArtist = "2hollis",
                    genre = "Electronic",
                    year = 2023,
                    trackNumber = 1,
                    discNumber = 1,
                    durationMs = 180_000L,
                    bitrateKbps = 900,
                    sampleRateHz = 44_100,
                    bitDepth = 16,
                    format = "FLAC",
                    artPath = null
                )
                db.upsertTracks(listOf(track))
                db.saveLyrics("t1", "[00:01.00]Hello", "LRCLIB", syncOffsetMs = 150, userEdited = true)
                db.setFavorite("t1", true)
                val pl = db.createPlaylist("Gym")
                db.addTrackToPlaylist(pl.id, "t1")
                db.recordPlay("t1", 45_000L)

                val tracks = db.getAllTracks()
                assertEquals(1, tracks.size)
                assertTrue(tracks[0].isFavorite)
                assertEquals(1, tracks[0].playCount)
                assertEquals("FLAC 16/44.1", tracks[0].qualityBadge)

                val lyrics = db.getLyrics("t1")
                assertNotNull(lyrics)
                assertEquals(150, lyrics?.syncOffsetMs)

                val playlists = db.getPlaylists()
                assertEquals(listOf("t1"), playlists[0].trackIds)

                val manifest = db.exportSyncManifest(DesktopSettings(syncDeviceName = "TestPC"))
                assertEquals(1, manifest.tracks.size)
                assertEquals(1, manifest.lyrics.size)
                assertEquals(1, manifest.playlists.size)
                assertEquals(1, manifest.favorites.size)
                assertEquals(1, manifest.playHistory.size)

                db.deleteLyrics("t1")
                assertNull(db.getLyrics("t1"))
            }
        } finally {
            tempFile.delete()
        }
    }
}
