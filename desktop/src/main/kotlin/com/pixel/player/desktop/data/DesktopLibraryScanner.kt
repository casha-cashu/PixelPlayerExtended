package com.pixel.player.desktop.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.math.sqrt

data class ScanProgress(
    val current: Int,
    val total: Int,
    val currentFile: String
)

class DesktopLibraryScanner(
    private val database: DesktopDatabase,
    private val artCacheDir: File = DesktopPaths.artCacheDir
) {

    init {
        jaudiotaggerLogger.level = Level.OFF
        jaudiotaggerLogger.useParentHandlers = false
        artCacheDir.mkdirs()
    }

    suspend fun scanFolders(
        folders: List<String>,
        onProgress: (ScanProgress) -> Unit = {}
    ): List<DesktopTrack> = withContext(Dispatchers.IO) {
        val existingByPath = database.getAllTracks().associateBy { it.filePath }
        val audioFiles = mutableListOf<Pair<File, File>>() // (root, file)
        for (folderPath in folders.distinct()) {
            val root = File(folderPath)
            if (!root.isDirectory) continue
            root.walkTopDown()
                .filter { it.isFile && it.extension.lowercase(Locale.ROOT) in AUDIO_EXTENSIONS }
                .forEach { audioFiles += root to it }
        }

        val scanned = mutableListOf<DesktopTrack>()
        val validPaths = HashSet<String>(audioFiles.size)

        audioFiles.forEachIndexed { idx, (root, file) ->
            validPaths += file.absolutePath
            onProgress(ScanProgress(idx + 1, audioFiles.size, file.name))

            val existing = existingByPath[file.absolutePath]
            val track = if (
                existing != null &&
                existing.fileSize == file.length() &&
                existing.modifiedAtMs == file.lastModified() &&
                (existing.artPath == null || File(existing.artPath).isFile)
            ) {
                importSidecarLyricsIfNeeded(existing.id, file)
                existing
            } else {
                runCatching { readTrack(root, file) }.getOrNull()
                    ?.also { importSidecarLyricsIfNeeded(it.id, file, embeddedFallback = extractEmbeddedLyrics(file)) }
            }
            if (track != null) scanned += track
        }

        if (scanned.isNotEmpty()) database.upsertTracks(scanned)
        if (folders.any { File(it).isDirectory }) {
            database.removeMissingTracks(validPaths)
        }
        database.getAllTracks()
    }

    private fun readTrack(root: File, file: File): DesktopTrack {
        val relativePath = runCatching { file.relativeTo(root).invariantSeparatorsPath }.getOrDefault(file.name)
        val fileHash = fastContentFingerprint(file)
        val id = sha256Hex(relativePath.ifBlank { file.name }).take(24)

        val audioFile = AudioFileIO.read(file)
        val header = audioFile.audioHeader
        val tag = audioFile.tag

        val fallback = parseTitleArtistFromFileName(file.nameWithoutExtension)
        val title = tag?.getFirst(FieldKey.TITLE)?.trim().orEmpty().ifBlank { fallback.first }
        val artist = tag?.getFirst(FieldKey.ARTIST)?.trim().orEmpty().ifBlank { fallback.second }
        val albumArtist = tag?.getFirst(FieldKey.ALBUM_ARTIST)?.trim().orEmpty().ifBlank { artist }
        val album = tag?.getFirst(FieldKey.ALBUM)?.trim().orEmpty().ifBlank { file.parentFile?.name ?: "Single" }
        val genre = tag?.getFirst(FieldKey.GENRE)?.trim().orEmpty()
        val year = tag?.getFirst(FieldKey.YEAR)?.take(4)?.toIntOrNull() ?: 0
        val trackNumber = tag?.getFirst(FieldKey.TRACK)?.substringBefore("/")?.trim()?.toIntOrNull() ?: 0
        val discNumber = tag?.getFirst(FieldKey.DISC_NO)?.substringBefore("/")?.trim()?.toIntOrNull() ?: 1

        val durationMs = (header?.trackLength ?: 0) * 1000L
        val bitrateKbps = header?.bitRateAsNumber?.toInt() ?: 0
        val sampleRateHz = header?.sampleRateAsNumber ?: 0
        val bitDepth = header?.bitsPerSample?.takeIf { it > 0 } ?: 0
        val format = file.extension.uppercase(Locale.ROOT)

        val artPath = extractAndCacheArtwork(tag, fileHash)

        return DesktopTrack(
            id = id,
            filePath = file.absolutePath,
            relativePath = relativePath,
            sha256 = fileHash,
            fileSize = file.length(),
            modifiedAtMs = file.lastModified(),
            title = title,
            artist = artist,
            album = album,
            albumArtist = albumArtist,
            genre = genre,
            year = year,
            trackNumber = trackNumber,
            discNumber = discNumber,
            durationMs = durationMs,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            bitDepth = bitDepth,
            format = format,
            artPath = artPath
        )
    }

    private fun extractAndCacheArtwork(tag: org.jaudiotagger.tag.Tag?, hashKey: String): String? {
        val artwork = runCatching { tag?.firstArtwork }.getOrNull() ?: return null
        val bytes = runCatching { artwork.binaryData }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null
        val ext = when {
            artwork.mimeType?.contains("png", ignoreCase = true) == true -> "png"
            artwork.mimeType?.contains("webp", ignoreCase = true) == true -> "webp"
            else -> "jpg"
        }
        val target = File(artCacheDir, "${hashKey.take(20)}.$ext")
        if (!target.isFile || target.length() == 0L) {
            runCatching { target.writeBytes(bytes) }.getOrNull() ?: return null
        }
        return target.absolutePath
    }

    private fun extractEmbeddedLyrics(file: File): String? = runCatching {
        val tag = AudioFileIO.read(file).tag ?: return null
        tag.getFirst(FieldKey.LYRICS)?.trim()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun importSidecarLyricsIfNeeded(
        trackId: String,
        audioFile: File,
        embeddedFallback: String? = null
    ) {
        val existing = database.getLyrics(trackId)
        if (existing != null && existing.userEdited) return

        val base = audioFile.nameWithoutExtension
        val dir = audioFile.parentFile ?: return
        val sidecar = listOf("ttml", "lrc", "elrc")
            .map { File(dir, "$base.$it") }
            .firstOrNull { it.isFile && it.length() > 0L }

        if (sidecar != null) {
            val content = runCatching { sidecar.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
            if (content != null && existing?.rawContent != content) {
                database.saveLyrics(
                    trackId = trackId,
                    rawContent = content,
                    provider = "Local File",
                    syncOffsetMs = existing?.syncOffsetMs ?: 0,
                    userEdited = false
                )
            }
            return
        }
        if (existing == null && !embeddedFallback.isNullOrBlank()) {
            database.saveLyrics(
                trackId = trackId,
                rawContent = embeddedFallback,
                provider = "Embedded",
                syncOffsetMs = 0,
                userEdited = false
            )
        }
    }

    suspend fun extractWaveform(track: DesktopTrack, bars: Int = 96): List<Float> = withContext(Dispatchers.IO) {
        database.getWaveform(track.id)?.takeIf { it.size == bars }?.let { return@withContext it }

        val peaks = runCatching {
            val proc = ProcessBuilder(
                "ffmpeg", "-v", "error", "-i", track.filePath,
                "-ac", "1", "-ar", "1000", "-f", "s16le", "-"
            ).redirectErrorStream(false).start()
            val bytes = proc.inputStream.readBytes()
            proc.waitFor()
            if (bytes.size < bars * 2) return@runCatching null
            val samples = bytes.size / 2
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val window = (samples / bars).coerceAtLeast(1)
            val raw = FloatArray(bars)
            var maxVal = 0.001f
            for (b in 0 until bars) {
                val start = b * window
                val end = minOf(samples, start + window)
                var sumSq = 0.0
                var count = 0
                for (i in start until end) {
                    val v = bb.getShort(i * 2) / 32768.0
                    sumSq += v * v
                    count++
                }
                val rms = if (count > 0) sqrt(sumSq / count).toFloat() else 0f
                raw[b] = rms
                if (rms > maxVal) maxVal = rms
            }
            raw.map { (it / maxVal).coerceIn(0.12f, 1f) }
        }.getOrNull() ?: List(bars) { i ->
            (0.28f + 0.45f * kotlin.math.abs(kotlin.math.sin(i * 0.42f + track.id.hashCode() * 0.1f))).coerceIn(0.18f, 0.9f)
        }

        database.saveWaveform(track.id, peaks)
        peaks
    }

    private fun parseTitleArtistFromFileName(name: String): Pair<String, String> {
        val parts = name.split(" - ", limit = 2)
        return if (parts.size == 2) {
            parts[1].trim() to parts[0].trim()
        } else {
            name.trim() to "Unknown Artist"
        }
    }

    private fun fastContentFingerprint(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val size = file.length()
        md.update(size.toString().toByteArray(Charsets.UTF_8))
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            var totalRead = 0L
            // Hash full small files (<2 MB), or head+tail fingerprint for instant large-library scanning
            if (size <= 2 * 1024 * 1024) {
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            } else {
                val n = input.read(buf)
                if (n > 0) {
                    md.update(buf, 0, n)
                    totalRead += n
                }
                if (size > totalRead + buf.size) {
                    input.skip(size - totalRead - buf.size)
                    val tail = input.read(buf)
                    if (tail > 0) md.update(buf, 0, tail)
                }
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256Hex(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        private val jaudiotaggerLogger: Logger = Logger.getLogger("org.jaudiotagger")
        val AUDIO_EXTENSIONS = setOf("flac", "mp3", "m4a", "aac", "ogg", "opus", "wav", "alac", "aiff", "wv")
    }
}
