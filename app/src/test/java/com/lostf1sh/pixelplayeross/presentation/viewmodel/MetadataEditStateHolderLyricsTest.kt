package com.lostf1sh.pixelplayeross.presentation.viewmodel

import com.lostf1sh.pixelplayeross.data.media.SongMetadataEditResult
import com.lostf1sh.pixelplayeross.data.media.SongMetadataEditor
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.repository.MusicRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test

class MetadataEditStateHolderLyricsTest {

    @Test
    fun saveMetadata_blankLyricsWhenSongHadNoInlineLyrics_doesNotResetLyrics() = runTest {
        val songMetadataEditor = mockk<SongMetadataEditor>(relaxed = true)
        val musicRepository = mockk<MusicRepository>(relaxed = true)
        val targetSong = testSong(lyrics = null)
        coEvery {
            songMetadataEditor.editSongMetadata(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()
            )
        } returns SongMetadataEditResult(success = true, updatedAlbumArtUri = null)
        coEvery { musicRepository.getSong("1") } returns flowOf(targetSong)

        val holder = MetadataEditStateHolder(
            songMetadataEditor = songMetadataEditor,
            musicRepository = musicRepository,
            imageCacheManager = mockk(relaxed = true),
            themeStateHolder = mockk(relaxed = true),
            context = mockk(relaxed = true),
        )

        holder.saveMetadata(
            song = targetSong,
            newTitle = "Updated Title",
            newArtist = "Artist",
            newAlbum = "Album",
            newAlbumArtist = "",
            newComposer = "",
            newGenre = "",
            newLyrics = "",
            newTrackNumber = 1,
            newDiscNumber = null,
            coverArtUpdate = null,
        )

        coVerify(exactly = 0) { musicRepository.resetLyrics(1L) }
    }

    @Test
    fun saveMetadata_blankLyricsWhenSongHadInlineLyrics_resetsLyrics() = runTest {
        val songMetadataEditor = mockk<SongMetadataEditor>(relaxed = true)
        val musicRepository = mockk<MusicRepository>(relaxed = true)
        val targetSong = testSong(lyrics = "[00:01.00]Old lyrics")
        coEvery {
            songMetadataEditor.editSongMetadata(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), any()
            )
        } returns SongMetadataEditResult(success = true, updatedAlbumArtUri = null)
        coEvery { musicRepository.getSong("1") } returns flowOf(targetSong.copy(lyrics = null))

        val holder = MetadataEditStateHolder(
            songMetadataEditor = songMetadataEditor,
            musicRepository = musicRepository,
            imageCacheManager = mockk(relaxed = true),
            themeStateHolder = mockk(relaxed = true),
            context = mockk(relaxed = true),
        )

        holder.saveMetadata(
            song = targetSong,
            newTitle = "Updated Title",
            newArtist = "Artist",
            newAlbum = "Album",
            newAlbumArtist = "",
            newComposer = "",
            newGenre = "",
            newLyrics = "",
            newTrackNumber = 1,
            newDiscNumber = null,
            coverArtUpdate = null,
        )

        coVerify(exactly = 1) { musicRepository.resetLyrics(1L) }
    }

    private fun testSong(lyrics: String?) = Song(
        id = "1",
        title = "Song",
        artist = "Artist",
        genre = null,
        albumArtUriString = null,
        artistId = 1L,
        albumId = 1L,
        contentUriString = "content://media/external/audio/media/1",
        duration = 180_000L,
        bitrate = null,
        sampleRate = null,
        album = "Album",
        path = "/storage/emulated/0/Music/song.flac",
        mimeType = "audio/flac",
        lyrics = lyrics,
    )
}
