package com.lostf1sh.pixelplayeross.data.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.truth.Truth.assertThat
import java.io.IOException
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlaylistMigrationTest {

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        instrumentation = InstrumentationRegistry.getInstrumentation(),
        databaseClass = PixelPlayerDatabase::class.java,
    )

    @Test
    @Throws(IOException::class)
    fun migrationFromFiveToSixPreservesRowsAndAllowsRepeatedSongs() {
        migrationHelper.createDatabase(DATABASE_NAME, 5).apply {
            execSQL(
                "INSERT INTO playlist_songs (playlist_id, song_id, sort_order) VALUES " +
                    "('playlist-1', 'intro', 0), " +
                    "('playlist-1', 'chorus', 1), " +
                    "('playlist-1', 'outro', 2)"
            )
            close()
        }

        migrationHelper.runMigrationsAndValidate(
            name = DATABASE_NAME,
            version = 6,
            validateDroppedTables = true,
            MIGRATION_5_6,
        ).use { database ->
            database.execSQL(
                "INSERT INTO playlist_songs (playlist_id, song_id, sort_order) " +
                    "VALUES ('playlist-1', 'chorus', 3)"
            )

            assertThat(database.playlistSongIds("playlist-1"))
                .containsExactly("intro", "chorus", "outro", "chorus")
                .inOrder()
        }
    }

    @Test
    @Throws(IOException::class)
    fun migrationFromEightToNineAddsCueWindowColumns() {
        migrationHelper.createDatabase(CUE_DATABASE_NAME, 8).apply {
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
                    "10, 'Track', 'Artist', 1, 'Album', 1, " +
                    "'content://media/10', 180000, '/music/a.flac', '/music')"
            )
            close()
        }

        migrationHelper.runMigrationsAndValidate(
            name = CUE_DATABASE_NAME,
            version = 9,
            validateDroppedTables = true,
            MIGRATION_8_9,
        ).use { database ->
            database.query("SELECT cue_start_ms, cue_end_ms FROM songs WHERE id = 10").use { cursor ->
                assertThat(cursor.moveToFirst()).isTrue()
                assertThat(cursor.isNull(0)).isTrue()
                assertThat(cursor.isNull(1)).isTrue()
            }

            database.execSQL(
                "INSERT INTO songs (" +
                    "id, title, artist_name, artist_id, album_name, album_id, " +
                    "content_uri_string, duration, file_path, parent_directory_path, " +
                    "cue_start_ms, cue_end_ms" +
                    ") VALUES (" +
                    "11, 'Cue Track', 'Artist', 1, 'Album', 1, " +
                    "'content://media/11', 60000, '/music/a.flac', '/music', 0, 60000)"
            )

            database.query("SELECT cue_start_ms, cue_end_ms FROM songs WHERE id = 11").use { cursor ->
                assertThat(cursor.moveToFirst()).isTrue()
                assertThat(cursor.getLong(0)).isEqualTo(0L)
                assertThat(cursor.getLong(1)).isEqualTo(60000L)
            }
        }
    }

    private fun SupportSQLiteDatabase.playlistSongIds(playlistId: String): List<String> {
        return query(
            "SELECT song_id FROM playlist_songs WHERE playlist_id = ? ORDER BY sort_order",
            arrayOf(playlistId),
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
    }

    private companion object {
        const val DATABASE_NAME = "playlist-migration-test"
        const val CUE_DATABASE_NAME = "cue-migration-test"
    }
}
