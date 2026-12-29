package com.pixel.player.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.io.IOException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationEightToTenTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = PixelPlayerDatabase::class.java,
    )

    @Test
    @Throws(IOException::class)
    fun migrationFromEightToTenPreservesRowsAndValidatesSchema() {
        migrationHelper.createDatabase(DATABASE_NAME, 8).apply {
            execSQL("INSERT INTO artists (id, name, track_count) VALUES (1, 'Artist', 1)")
            execSQL(
                "INSERT INTO albums (id, title, artist_name, artist_id, song_count, date_added, year) " +
                    "VALUES (1, 'Album', 'Artist', 1, 1, 1000, 2026)"
            )
            execSQL(
                "INSERT INTO songs (" +
                    "id, title, artist_name, artist_id, album_name, album_id, " +
                    "content_uri_string, duration, file_path, parent_directory_path" +
                    ") VALUES (" +
                    "42, 'Song', 'Artist', 1, 'Album', 1, " +
                    "'content://42', 180000, '/music/a.flac', '/music')"
            )
            execSQL("INSERT INTO favorites (songId, isFavorite, timestamp) VALUES (42, 1, 999)")
            execSQL(
                "INSERT INTO navidrome_playlists (id, name, song_count, duration, public, last_sync_time) " +
                    "VALUES ('np1', 'NP', 1, 100, 0, 500)"
            )
            execSQL(
                "INSERT INTO navidrome_songs (id, navidrome_id, playlist_id, title, artist, album, " +
                    "duration, track_number, disc_number, year, path, date_added) " +
                    "VALUES ('ns1', 'nid1', 'np1', 'T', 'A', 'Al', 100, 1, 1, 2026, '/p', 500)"
            )
            execSQL(
                "INSERT INTO offline_tracks (download_id, attempt_id, song_id, source_uri, provider, " +
                    "title, state, bytes_downloaded, created_at, updated_at, error_message) " +
                    "VALUES ('d1', 'a1', 'ns1', 'u1', 'navidrome', 'T', 'DONE', 123, 1, 2, 'old')"
            )
            execSQL(
                "INSERT INTO gemini_lyrics_cache (trackKey, originalTextHash, structuredJson, createdAtEpochMs) " +
                    "VALUES ('k1', 'h1', '[]', 777)"
            )
            close()
        }

        migrationHelper.runMigrationsAndValidate(
            name = DATABASE_NAME,
            version = 10,
            validateDroppedTables = true,
            MIGRATION_8_9,
            MIGRATION_9_10,
        ).use { db ->
            db.query("SELECT title, title_folded, cue_start_ms, cue_end_ms FROM songs WHERE id = 42").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("Song")
                assertThat(c.getString(1)).isEqualTo("song")
                assertThat(c.isNull(2)).isTrue()
                assertThat(c.isNull(3)).isTrue()
            }
            db.query("SELECT isFavorite, timestamp, customPosition FROM favorites WHERE songId = 42").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getInt(0)).isEqualTo(1)
                assertThat(c.getLong(1)).isEqualTo(999L)
                assertThat(c.getInt(2)).isEqualTo(0)
            }
            db.query("SELECT account_id, id, name FROM navidrome_playlists").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("")
                assertThat(c.getString(1)).isEqualTo("np1")
                assertThat(c.getString(2)).isEqualTo("NP")
            }
            db.query("SELECT account_id, id, navidrome_id FROM navidrome_songs").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("")
                assertThat(c.getString(1)).isEqualTo("ns1")
                assertThat(c.getString(2)).isEqualTo("nid1")
            }
            db.query("SELECT download_id, title, state, bytes_downloaded FROM offline_tracks").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("d1")
                assertThat(c.getString(1)).isEqualTo("T")
                assertThat(c.getString(2)).isEqualTo("DONE")
                assertThat(c.getLong(3)).isEqualTo(123L)
            }
            db.query("SELECT trackKey, structuredJson FROM gemini_lyrics_cache").use { c ->
                assertThat(c.moveToFirst()).isTrue()
                assertThat(c.getString(0)).isEqualTo("k1")
                assertThat(c.getString(1)).isEqualTo("[]")
            }
        }
    }

    private companion object {
        const val DATABASE_NAME = "migration-eight-to-ten-test"
    }
}
