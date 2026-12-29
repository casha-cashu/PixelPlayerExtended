package com.pixel.player.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private fun SupportSQLiteDatabase.hasColumn(table: String, column: String): Boolean {
    query("PRAGMA table_info(`$table`)").use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        if (nameIndex < 0) return false
        while (cursor.moveToNext()) {
            if (cursor.getString(nameIndex) == column) return true
        }
    }
    return false
}

private fun SupportSQLiteDatabase.addColumnIfMissing(table: String, column: String, ddl: String) {
    if (!hasColumn(table, column)) {
        execSQL("ALTER TABLE `$table` ADD COLUMN $ddl")
    }
}

/**
 * v8 -> v9: Add nullable `cue_start_ms` and `cue_end_ms` columns for virtual CUE sheet tracks.
 * Note: lowercase `DEFAULT null` must match Room's `@ColumnInfo(defaultValue = "null")` verbatim.
 */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.addColumnIfMissing("songs", "cue_start_ms", "`cue_start_ms` INTEGER DEFAULT null")
        db.addColumnIfMissing("songs", "cue_end_ms", "`cue_end_ms` INTEGER DEFAULT null")
    }
}

/**
 * v9 -> v10: Lossless upgrade from PixelPlayer Extended v9 onto the PixelPlayer 1.0.0-alpha.40 schema
 * while preserving `gemini_lyrics_cache`, songs, playlists, favorites, lyrics, bookmarks, engagements,
 * and cloud caches.
 */
val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // 1. Ensure Gemini cache table and create the 6 new alpha.40 tables.
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `gemini_lyrics_cache` (`trackKey` TEXT NOT NULL, `originalTextHash` TEXT NOT NULL, `structuredJson` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`trackKey`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `excluded_folders` (`path` TEXT NOT NULL, PRIMARY KEY(`path`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `hidden_artists` (`owner` TEXT NOT NULL, `artist_id` INTEGER NOT NULL, PRIMARY KEY(`owner`, `artist_id`))"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_hidden_artists_artist_id` ON `hidden_artists` (`artist_id`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `lyrics_lookups` (`songId` INTEGER NOT NULL, `missedQuery` TEXT, `missedAt` INTEGER NOT NULL, `rejectedContent` TEXT NOT NULL, PRIMARY KEY(`songId`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `playback_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `song_id` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `duration_ms` INTEGER NOT NULL, `start_timestamp` INTEGER NOT NULL, `end_timestamp` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_events_end_timestamp` ON `playback_events` (`end_timestamp`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_events_timestamp` ON `playback_events` (`timestamp`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_playback_events_song_id_end_timestamp` ON `playback_events` (`song_id`, `end_timestamp`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `removed_songs` (`song_id` INTEGER NOT NULL, `title` TEXT NOT NULL, `artist_name` TEXT NOT NULL, `album_name` TEXT NOT NULL, `track_number` INTEGER NOT NULL, `duration` INTEGER NOT NULL, `file_path` TEXT NOT NULL, `media_store_date_added` INTEGER NOT NULL, `mb_recording_id` TEXT, `mb_release_id` TEXT, `mb_artist_id` TEXT, `deleted_at` INTEGER, `hidden_at` INTEGER, `cue_start_ms` INTEGER, `cue_end_ms` INTEGER, `cue_image_id` INTEGER, PRIMARY KEY(`song_id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `song_id_moves` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `batch` TEXT NOT NULL, `old_id` INTEGER NOT NULL, `new_id` INTEGER NOT NULL, `title` TEXT NOT NULL, `duration` INTEGER NOT NULL)"
        )

        // 2. Add nullable columns to existing tables.
        db.addColumnIfMissing("albums", "title_folded", "`title_folded` TEXT")
        db.addColumnIfMissing("albums", "artist_name_folded", "`artist_name_folded` TEXT")
        db.addColumnIfMissing("albums", "album_artist_folded", "`album_artist_folded` TEXT")
        db.execSQL(
            "UPDATE `albums` SET `title_folded` = COALESCE(`title_folded`, LOWER(`title`)), `artist_name_folded` = COALESCE(`artist_name_folded`, LOWER(`artist_name`)), `album_artist_folded` = COALESCE(`album_artist_folded`, LOWER(`album_artist`))"
        )

        db.addColumnIfMissing("artists", "name_folded", "`name_folded` TEXT")
        db.execSQL(
            "UPDATE `artists` SET `name_folded` = COALESCE(`name_folded`, LOWER(`name`))"
        )

        db.addColumnIfMissing("jellyfin_songs", "replay_gain_track_db", "`replay_gain_track_db` REAL")
        db.addColumnIfMissing("jellyfin_songs", "replay_gain_album_db", "`replay_gain_album_db` REAL")

        db.addColumnIfMissing("lyrics", "fileModifiedAt", "`fileModifiedAt` INTEGER")

        db.addColumnIfMissing("songs", "title_folded", "`title_folded` TEXT")
        db.addColumnIfMissing("songs", "artist_name_folded", "`artist_name_folded` TEXT")
        db.addColumnIfMissing("songs", "album_name_folded", "`album_name_folded` TEXT")
        db.execSQL(
            "UPDATE `songs` SET `title_folded` = COALESCE(`title_folded`, LOWER(`title`)), `artist_name_folded` = COALESCE(`artist_name_folded`, LOWER(`artist_name`)), `album_name_folded` = COALESCE(`album_name_folded`, LOWER(`album_name`))"
        )

        // 3. Rebuild `favorites` (customPosition has no SQL DEFAULT in schema v10).
        db.execSQL("DROP TABLE IF EXISTS `favorites_v10`")
        db.execSQL(
            "CREATE TABLE `favorites_v10` (`songId` INTEGER NOT NULL, `isFavorite` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `customPosition` INTEGER NOT NULL, PRIMARY KEY(`songId`))"
        )
        db.execSQL(
            "INSERT INTO `favorites_v10` (`songId`, `isFavorite`, `timestamp`, `customPosition`) SELECT `songId`, `isFavorite`, `timestamp`, 0 FROM `favorites`"
        )
        db.execSQL("DROP TABLE `favorites`")
        db.execSQL("ALTER TABLE `favorites_v10` RENAME TO `favorites`")

        // 4. Rebuild `navidrome_playlists` (PRIMARY KEY changed to `(account_id, id)`).
        db.execSQL("DROP TABLE IF EXISTS `navidrome_playlists_v10`")
        db.execSQL(
            "CREATE TABLE `navidrome_playlists_v10` (`account_id` TEXT NOT NULL, `id` TEXT NOT NULL, `name` TEXT NOT NULL, `comment` TEXT, `owner` TEXT, `cover_art_id` TEXT, `song_count` INTEGER NOT NULL, `duration` INTEGER NOT NULL, `public` INTEGER NOT NULL, `last_sync_time` INTEGER NOT NULL, PRIMARY KEY(`account_id`, `id`))"
        )
        db.execSQL(
            "INSERT INTO `navidrome_playlists_v10` (`account_id`, `id`, `name`, `comment`, `owner`, `cover_art_id`, `song_count`, `duration`, `public`, `last_sync_time`) SELECT '', `id`, `name`, `comment`, `owner`, `cover_art_id`, `song_count`, `duration`, `public`, `last_sync_time` FROM `navidrome_playlists`"
        )
        db.execSQL("DROP TABLE `navidrome_playlists`")
        db.execSQL("ALTER TABLE `navidrome_playlists_v10` RENAME TO `navidrome_playlists`")

        // 5. Rebuild `navidrome_songs` (PRIMARY KEY changed to `(account_id, id)` + ReplayGain columns).
        db.execSQL("DROP TABLE IF EXISTS `navidrome_songs_v10`")
        db.execSQL(
            "CREATE TABLE `navidrome_songs_v10` (`account_id` TEXT NOT NULL, `id` TEXT NOT NULL, `navidrome_id` TEXT NOT NULL, `playlist_id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artist_id` TEXT, `album_artist` TEXT, `album` TEXT NOT NULL, `album_id` TEXT, `cover_art_id` TEXT, `duration` INTEGER NOT NULL, `track_number` INTEGER NOT NULL, `disc_number` INTEGER NOT NULL, `is_explicit` INTEGER NOT NULL DEFAULT 0, `year` INTEGER NOT NULL, `genre` TEXT, `bitRate` INTEGER, `mime_type` TEXT, `suffix` TEXT, `path` TEXT NOT NULL, `date_added` INTEGER NOT NULL, `replay_gain_track_db` REAL, `replay_gain_album_db` REAL, PRIMARY KEY(`account_id`, `id`))"
        )
        db.execSQL(
            "INSERT INTO `navidrome_songs_v10` (`account_id`, `id`, `navidrome_id`, `playlist_id`, `title`, `artist`, `artist_id`, `album_artist`, `album`, `album_id`, `cover_art_id`, `duration`, `track_number`, `disc_number`, `is_explicit`, `year`, `genre`, `bitRate`, `mime_type`, `suffix`, `path`, `date_added`, `replay_gain_track_db`, `replay_gain_album_db`) SELECT '', `id`, `navidrome_id`, `playlist_id`, `title`, `artist`, `artist_id`, `album_artist`, `album`, `album_id`, `cover_art_id`, `duration`, `track_number`, `disc_number`, `is_explicit`, `year`, `genre`, `bitRate`, `mime_type`, `suffix`, `path`, `date_added`, NULL, NULL FROM `navidrome_songs`"
        )
        db.execSQL("DROP TABLE `navidrome_songs`")
        db.execSQL("ALTER TABLE `navidrome_songs_v10` RENAME TO `navidrome_songs`")

        // 6. Rebuild `offline_tracks` (replaced `error_message` with `artist`, `error_code`, `export_uri`).
        db.execSQL("DROP TABLE IF EXISTS `offline_tracks_v10`")
        db.execSQL(
            "CREATE TABLE `offline_tracks_v10` (`download_id` TEXT NOT NULL, `attempt_id` TEXT NOT NULL, `song_id` TEXT NOT NULL, `source_uri` TEXT NOT NULL, `provider` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT, `mime_type` TEXT, `local_path` TEXT, `state` TEXT NOT NULL, `bytes_downloaded` INTEGER NOT NULL, `total_bytes` INTEGER, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, `error_code` TEXT, `export_uri` TEXT, PRIMARY KEY(`download_id`))"
        )
        db.execSQL(
            "INSERT INTO `offline_tracks_v10` (`download_id`, `attempt_id`, `song_id`, `source_uri`, `provider`, `title`, `artist`, `mime_type`, `local_path`, `state`, `bytes_downloaded`, `total_bytes`, `created_at`, `updated_at`, `error_code`, `export_uri`) SELECT `download_id`, `attempt_id`, `song_id`, `source_uri`, `provider`, `title`, NULL, `mime_type`, `local_path`, `state`, `bytes_downloaded`, `total_bytes`, `created_at`, `updated_at`, NULL, NULL FROM `offline_tracks`"
        )
        db.execSQL("DROP TABLE `offline_tracks`")
        db.execSQL("ALTER TABLE `offline_tracks_v10` RENAME TO `offline_tracks`")

        // 7. Reconcile indices across all modified tables to match schema v10 verbatim.
        // albums
        db.execSQL("DROP INDEX IF EXISTS `index_albums_album_artist`")
        db.execSQL("DROP INDEX IF EXISTS `index_albums_artist_name`")
        db.execSQL("DROP INDEX IF EXISTS `index_albums_title`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_title_folded_artist_name_folded_id` ON `albums` (`title_folded`, `artist_name_folded`, `id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_album_artist_folded_title_folded_id` ON `albums` (`album_artist_folded`, `title_folded`, `id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_year` ON `albums` (`year`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_albums_date_added` ON `albums` (`date_added`)")

        // artists
        db.execSQL("DROP INDEX IF EXISTS `index_artists_name`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_artists_name_folded_id` ON `artists` (`name_folded`, `id`)")

        // audio_bookmarks
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_bookmarks_created_time` ON `audio_bookmarks` (`created_time`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audio_bookmarks_song_id_created_time` ON `audio_bookmarks` (`song_id`, `created_time`)")

        // favorites
        db.execSQL("DROP INDEX IF EXISTS `index_favorites_timestamp`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_isFavorite_timestamp_songId` ON `favorites` (`isFavorite`, `timestamp`, `songId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_isFavorite_customPosition_timestamp_songId` ON `favorites` (`isFavorite` ASC, `customPosition` ASC, `timestamp` DESC, `songId` DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_isFavorite_songId` ON `favorites` (`isFavorite`, `songId`)")

        // jellyfin_songs
        db.execSQL("DROP INDEX IF EXISTS `index_jellyfin_songs_playlist_id`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_jellyfin_songs_date_added` ON `jellyfin_songs` (`date_added`)")

        // listenbrainz_pending_listens
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_listenbrainz_pending_listens_listened_at_ms` ON `listenbrainz_pending_listens` (`listened_at_ms`)")

        // navidrome_songs
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_navidrome_songs_account_id_navidrome_id` ON `navidrome_songs` (`account_id`, `navidrome_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_navidrome_songs_account_id_playlist_id_date_added` ON `navidrome_songs` (`account_id`, `playlist_id`, `date_added`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_navidrome_songs_date_added` ON `navidrome_songs` (`date_added`)")

        // offline_tracks
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_offline_tracks_source_uri` ON `offline_tracks` (`source_uri`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_tracks_song_id` ON `offline_tracks` (`song_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_tracks_state_updated_at` ON `offline_tracks` (`state`, `updated_at`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_tracks_state_created_at` ON `offline_tracks` (`state`, `created_at`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_offline_tracks_updated_at` ON `offline_tracks` (`updated_at`)")

        // playlist_songs
        db.execSQL("DROP INDEX IF EXISTS `index_playlist_songs_playlist_id_sort_order`")

        // search_history
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_query` ON `search_history` (`query`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_search_history_timestamp` ON `search_history` (`timestamp`)")

        // song_artist_cross_ref
        db.execSQL("DROP INDEX IF EXISTS `index_song_artist_cross_ref_artist_id`")
        db.execSQL("DROP INDEX IF EXISTS `index_song_artist_cross_ref_song_id`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_artist_cross_ref_artist_id_song_id` ON `song_artist_cross_ref` (`artist_id`, `song_id`)")

        // song_engagements
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_song_engagements_last_played_timestamp` ON `song_engagements` (`last_played_timestamp`)")

        // songs
        db.execSQL("DROP INDEX IF EXISTS `index_songs_album_artist_id`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_album_id`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_artist_id`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_artist_name`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_date_added`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_duration`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_genre`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_parent_directory_path`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_parent_directory_path_source_type_id`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_source_type`")
        db.execSQL("DROP INDEX IF EXISTS `index_songs_title`")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_title_folded_id` ON `songs` (`title_folded`, `id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album_id_source_type_parent_directory_path` ON `songs` (`album_id`, `source_type`, `parent_directory_path`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_artist_id_parent_directory_path` ON `songs` (`artist_id`, `parent_directory_path`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_artist_name_folded_title_folded_id` ON `songs` (`artist_name_folded`, `title_folded`, `id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album_name_folded_id` ON `songs` (`album_name_folded`, `id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_genre_parent_directory_path` ON `songs` (`genre`, `parent_directory_path`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album_art_uri_string` ON `songs` (`album_art_uri_string`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_date_added_id` ON `songs` (`date_added`, `id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_duration_id` ON `songs` (`duration`, `id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_source_type_album_id` ON `songs` (`source_type`, `album_id`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_source_type_content_uri_string` ON `songs` (`source_type`, `content_uri_string`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_album_artist_id_source_type_parent_directory_path` ON `songs` (`album_artist_id`, `source_type`, `parent_directory_path`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_songs_parent_directory_path_title_folded_title_source_type_album_art_uri_string` ON `songs` (`parent_directory_path`, `title_folded`, `title`, `source_type`, `album_art_uri_string`)")

        // 8. Re-install runtime triggers and rebuild FTS4 table for folded columns.
        PixelPlayerDatabase.installFavoriteSyncTriggers(db)
        PixelPlayerDatabase.installSongsSearchSyncTriggers(db)
        db.execSQL("DELETE FROM `songs_fts`")
        db.execSQL(
            "INSERT INTO `songs_fts`(rowid, title, artist_name) SELECT `id`, `title_folded`, `artist_name_folded` FROM `songs`"
        )
    }
}
