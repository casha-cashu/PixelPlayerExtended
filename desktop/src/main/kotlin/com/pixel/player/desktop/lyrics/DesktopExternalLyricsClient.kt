package com.pixel.player.desktop.lyrics

import com.pixel.player.desktop.data.DesktopPaths
import com.pixel.player.desktop.data.DesktopTrack
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs

/**
 * Pure-JVM port of Android `ExternalLyricsProvidersClient.kt` supporting all 6 online
 * providers with exact mobile query keys, payload parsers, Apple Music JWT token scraping,
 * redirect handling, and bounded batch timeouts.
 */
class DesktopExternalLyricsClient {

    internal data class CleanQuery(
        val title: String,
        val artist: String,
        val album: String,
        val durationSec: Int
    )

    internal data class BinimumMatch(
        val lyricsUrl: String,
        val title: String,
        val artist: String,
        val durationSec: Int
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .callTimeout(7, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val tokenClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val warmupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var cachedAppleToken: String? = null

    @Volatile
    private var appleTokenWarmupStarted: Boolean = false
    private val appleTokenMutex = Mutex()

    fun warmUpAppleToken() {
        if (cachedAppleToken != null || appleTokenWarmupStarted) return
        appleTokenWarmupStarted = true
        warmupScope.launch {
            runCatching { getAppleToken(forceRefresh = false, allowNetworkFetch = true) }
        }
    }

    suspend fun searchForTrack(
        track: DesktopTrack,
        enabledProviderIds: Set<String> = ALL_PROVIDER_IDS
    ): List<LyricsSearchCandidate> = searchByQuery(
        title = track.title,
        artist = track.artist,
        album = track.album,
        durationSec = (track.durationMs / 1000L).toInt(),
        enabledProviderIds = enabledProviderIds,
        fastAutoMode = true
    )

    suspend fun searchByQuery(
        title: String,
        artist: String?,
        album: String = "",
        durationSec: Int = 0,
        enabledProviderIds: Set<String> = ALL_PROVIDER_IDS,
        fastAutoMode: Boolean = false
    ): List<LyricsSearchCandidate> = withContext(Dispatchers.IO) {
        val query = buildQuery(
            rawTitle = title,
            rawArtist = artist.orEmpty(),
            rawAlbum = album,
            durationMs = durationSec * 1000L
        ) ?: return@withContext emptyList()

        val active = enabledProviderIds.ifEmpty { ALL_PROVIDER_IDS }
        val fetchers = buildList<Pair<String, suspend () -> List<LyricsSearchCandidate>>> {
            if (PROVIDER_BETTER_LYRICS in active) {
                add(PROVIDER_BETTER_LYRICS to { fetchBetterLyrics(query) })
            }
            if (PROVIDER_LYRICS_PLUS in active) {
                add(PROVIDER_LYRICS_PLUS to { fetchLyricsPlus(query) })
            }
            if (PROVIDER_BINIMUM in active) {
                add(PROVIDER_BINIMUM to { fetchBinimum(query) })
            }
            if (PROVIDER_LRCMUX in active) {
                add(PROVIDER_LRCMUX to { fetchLrcmux(query) })
            }
            if (PROVIDER_PAXSENIX in active) {
                add(PROVIDER_PAXSENIX to { fetchPaxsenix(query, allowHeavyTokenFetch = !fastAutoMode) })
            }
            if (PROVIDER_LRCLIB in active) {
                add(PROVIDER_LRCLIB to { fetchLrclib(query) })
            }
        }
        if (fetchers.isEmpty()) return@withContext emptyList()

        coroutineScope {
            val channel = Channel<List<LyricsSearchCandidate>>(capacity = fetchers.size)
            val jobs = fetchers.map { (_, block) ->
                launch(Dispatchers.IO) {
                    val result = try {
                        block()
                    } catch (c: CancellationException) {
                        throw c
                    } catch (_: Exception) {
                        emptyList()
                    }
                    channel.trySend(result)
                }
            }

            val collected = mutableListOf<LyricsSearchCandidate>()
            val deadline = System.currentTimeMillis() +
                if (fastAutoMode) AUTO_PROVIDER_BATCH_TIMEOUT_MS else PICKER_PROVIDER_BATCH_TIMEOUT_MS
            var syncedDeadline: Long? = null

            var completed = 0
            while (completed < fetchers.size) {
                val activeDeadline = listOfNotNull(deadline, syncedDeadline).min()
                val remainingMs = activeDeadline - System.currentTimeMillis()
                if (remainingMs <= 0L) break

                val received = withTimeoutOrNull(remainingMs) { channel.receiveCatching() } ?: break
                completed++
                val items = received.getOrNull().orEmpty()
                if (items.isNotEmpty()) {
                    collected.addAll(items)
                    if (fastAutoMode) {
                        if (items.any { it.isWordSynced }) {
                            syncedDeadline = minOf(deadline, System.currentTimeMillis() + 250L)
                        } else if (items.any { it.isSynced } && syncedDeadline == null) {
                            syncedDeadline = minOf(deadline, System.currentTimeMillis() + SYNCED_HEDGE_WAIT_MS)
                        }
                    }
                }
            }

            jobs.forEach { it.cancel() }
            channel.close()

            collected
                .distinctBy { "${it.providerId}:${it.rawContent.trim().hashCode()}" }
                .sortedWith(
                    compareByDescending<LyricsSearchCandidate> { it.isWordSynced }
                        .thenByDescending { it.isSynced }
                        .thenBy { providerPriority(it.providerId) }
                        .thenBy {
                            if (query.durationSec > 0 && it.durationSec > 0) {
                                abs(it.durationSec - query.durationSec)
                            } else {
                                999
                            }
                        }
                )
        }
    }

    internal fun buildQuery(
        rawTitle: String,
        rawArtist: String,
        rawAlbum: String,
        durationMs: Long
    ): CleanQuery? {
        var artist = rawArtist.trim()
        if (artist.equals("<unknown>", ignoreCase = true) || artist.equals("unknown artist", ignoreCase = true)) {
            artist = ""
        }
        var title = rawTitle.trim()
            .replace(AUDIO_EXT_REGEX, "")
            .replace('_', ' ')
            .trim()
        if (artist.isEmpty()) {
            val dash = title.indexOf(" - ")
            if (dash > 0) {
                artist = title.substring(0, dash).trim()
                title = title.substring(dash + 3).trim()
            }
        }
        val stripped = title.replace(DECORATION_REGEX, "").trim()
        title = stripped.ifEmpty { title }
        if (title.isBlank()) return null

        val album = rawAlbum.trim()
            .takeUnless { it.equals("<unknown>", ignoreCase = true) }
            .orEmpty()
        val durationSec = if (durationMs > 0L) (durationMs / 1000L).toInt() else 0
        return CleanQuery(title = title, artist = artist, album = album, durationSec = durationSec)
    }

    // region Better Lyrics

    internal fun buildBetterLyricsCandidateUrls(query: CleanQuery): List<String> {
        fun buildUrl(includeDuration: Boolean, includeAlbum: Boolean): String =
            BETTER_LYRICS_URL.toHttpUrl().newBuilder()
                .addQueryParameter("s", query.title)
                .addQueryParameter("a", query.artist)
                .apply {
                    if (includeDuration && query.durationSec > 0) {
                        addQueryParameter("d", query.durationSec.toString())
                    }
                    if (includeAlbum && query.album.isNotBlank()) {
                        addQueryParameter("al", query.album)
                    }
                }
                .build()
                .toString()

        return buildList {
            if (query.durationSec > 0) {
                // Better Lyrics' public cache is keyed on `s+a+d` (without `al`).
                add(buildUrl(includeDuration = true, includeAlbum = false))
                if (query.album.isNotBlank()) {
                    add(buildUrl(includeDuration = true, includeAlbum = true))
                }
                add(buildUrl(includeDuration = false, includeAlbum = false))
            } else {
                add(buildUrl(includeDuration = false, includeAlbum = false))
                if (query.album.isNotBlank()) {
                    add(buildUrl(includeDuration = false, includeAlbum = true))
                }
            }
        }.distinct()
    }

    private suspend fun fetchBetterLyrics(query: CleanQuery): List<LyricsSearchCandidate> {
        if (query.artist.isBlank()) return emptyList()
        for (url in buildBetterLyricsCandidateUrls(query)) {
            val body = httpGetText(url, accept = "application/json") ?: continue
            val ttml = runCatching { JSONObject(body).optNonNullString("ttml") }.getOrNull() ?: continue
            val parsed = DesktopLyricsParser.parse(ttml, "Better Lyrics")
            if (!parsed.isSynced) continue
            return listOf(
                LyricsSearchCandidate(
                    id = "better-${query.title.hashCode()}-${query.artist.hashCode()}",
                    title = query.title,
                    artist = query.artist,
                    album = query.album,
                    durationSec = query.durationSec,
                    rawContent = ttml,
                    providerName = "Better Lyrics",
                    providerId = PROVIDER_BETTER_LYRICS,
                    isWordSynced = parsed.isWordSynced,
                    isSynced = true
                )
            )
        }
        return emptyList()
    }

    // endregion

    // region LRCLIB

    private suspend fun fetchLrclib(query: CleanQuery): List<LyricsSearchCandidate> {
        val q = listOf(query.artist, query.title).filter { it.isNotBlank() }.joinToString(" ")
        val url = LRCLIB_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", q)
            .build()
            .toString()
        val body = httpGetText(url, accept = "application/json") ?: return emptyList()
        val arr = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val synced = obj.optNonNullString("syncedLyrics")
                val plain = obj.optNonNullString("plainLyrics")
                val content = synced ?: plain ?: continue
                val parsed = DesktopLyricsParser.parse(content, "LRCLIB")
                add(
                    LyricsSearchCandidate(
                        id = "lrclib-${obj.optLong("id")}",
                        title = obj.optNonNullString("trackName") ?: query.title,
                        artist = obj.optNonNullString("artistName") ?: query.artist,
                        album = obj.optNonNullString("albumName") ?: query.album,
                        durationSec = obj.optDouble("duration", 0.0).toInt(),
                        rawContent = content,
                        providerName = "LRCLIB",
                        providerId = PROVIDER_LRCLIB,
                        isWordSynced = parsed.isWordSynced,
                        isSynced = parsed.isSynced
                    )
                )
            }
        }
    }

    // endregion

    // region LyricsPlus

    internal fun parseLyricsPlusPayload(
        body: String,
        fallbackTitle: String,
        fallbackArtist: String,
        fallbackAlbum: String,
        durationSec: Int
    ): LyricsSearchCandidate? {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val rows = obj.optJSONArray("lyrics") ?: return null
        val type = obj.optNonNullString("type").orEmpty()
        val isWord = type.equals("Word", ignoreCase = true)
        if (!isWord && !type.equals("Line", ignoreCase = true)) return null

        val lrcLines = mutableListOf<String>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val lineTimeMs = row.optLong("time", -1L).coerceAtLeast(0L)
            val timestamp = "[${DesktopLyricsParser.formatTimestamp(lineTimeMs)}]"

            if (isWord) {
                val syllables = row.optJSONArray("syllabus")
                val mainBuilder = StringBuilder()
                val bgBuilder = StringBuilder()

                if (syllables != null) {
                    for (j in 0 until syllables.length()) {
                        val syl = syllables.optJSONObject(j) ?: continue
                        if (syl.isNull("text")) continue
                        val text = syl.optString("text", "")
                        if (text.isEmpty()) continue
                        val startMs = syl.optLong("time", lineTimeMs).coerceAtLeast(0L)
                        val duration = syl.optLong("duration", 0L).coerceAtLeast(0L)
                        val endMs = if (duration > 0L) startMs + duration else startMs
                        val isBg = syl.optBoolean("isBackground", false)

                        val nextStartMs = findNextLyricsPlusStartMs(syllables, j + 1, isBg)
                        val endTag = if (endMs > startMs && (nextStartMs == null || nextStartMs > endMs)) {
                            "<${DesktopLyricsParser.formatTimestamp(endMs)}>"
                        } else {
                            ""
                        }
                        val tagged = "<${DesktopLyricsParser.formatTimestamp(startMs)}>$text$endTag"
                        if (isBg) {
                            bgBuilder.append(tagged)
                        } else {
                            mainBuilder.append(tagged)
                        }
                    }
                }

                val mainText = mainBuilder.toString().trim()
                val bgText = bgBuilder.toString().trim()
                if (mainText.isNotEmpty() || bgText.isNotEmpty()) {
                    lrcLines.add(timestamp + mainText)
                    if (bgText.isNotEmpty()) {
                        lrcLines.add("[bg:$bgText]")
                    }
                } else {
                    val plainRow = row.optNonNullString("text")?.trim().orEmpty()
                    if (plainRow.isNotEmpty()) lrcLines.add(timestamp + plainRow)
                }
            } else {
                val lineText = row.optNonNullString("text")?.trim().orEmpty()
                if (lineText.isNotEmpty()) {
                    lrcLines.add(timestamp + lineText)
                }
            }
        }

        val lrc = lrcLines.joinToString("\n").takeIf { it.isNotBlank() } ?: return null
        val parsed = DesktopLyricsParser.parse(lrc, "LyricsPlus")
        return LyricsSearchCandidate(
            id = "lyricsplus-${fallbackTitle.hashCode()}-${fallbackArtist.hashCode()}-${lrc.length}",
            title = fallbackTitle,
            artist = fallbackArtist,
            album = fallbackAlbum,
            durationSec = durationSec,
            rawContent = lrc,
            providerName = "LyricsPlus",
            providerId = PROVIDER_LYRICS_PLUS,
            isWordSynced = parsed.isWordSynced,
            isSynced = parsed.isSynced
        )
    }

    private fun findNextLyricsPlusStartMs(syllables: JSONArray, fromIndex: Int, matchBackground: Boolean): Long? {
        for (k in fromIndex until syllables.length()) {
            val item = syllables.optJSONObject(k) ?: continue
            if (item.optBoolean("isBackground", false) != matchBackground) continue
            if (item.isNull("text") || item.optString("text", "").isEmpty()) continue
            return item.optLong("time", -1L).takeIf { it >= 0L }
        }
        return null
    }

    private suspend fun fetchLyricsPlus(query: CleanQuery): List<LyricsSearchCandidate> {
        if (query.artist.isBlank()) return emptyList()
        val urls = buildList {
            if (query.album.isNotBlank()) {
                add(
                    LYRICS_PLUS_URL.toHttpUrl().newBuilder()
                        .addQueryParameter("title", query.title)
                        .addQueryParameter("artist", query.artist)
                        .apply {
                            if (query.durationSec > 0) addQueryParameter("duration", query.durationSec.toString())
                            addQueryParameter("album", query.album)
                        }
                        .build()
                        .toString()
                )
            }
            add(
                LYRICS_PLUS_URL.toHttpUrl().newBuilder()
                    .addQueryParameter("title", query.title)
                    .addQueryParameter("artist", query.artist)
                    .apply {
                        if (query.durationSec > 0) addQueryParameter("duration", query.durationSec.toString())
                    }
                    .build()
                    .toString()
            )
        }.distinct()

        for (url in urls) {
            val body = httpGetText(url, accept = "application/json") ?: continue
            val candidate = parseLyricsPlusPayload(
                body = body,
                fallbackTitle = query.title,
                fallbackArtist = query.artist,
                fallbackAlbum = query.album,
                durationSec = query.durationSec
            )
            if (candidate != null) return listOf(candidate)
        }
        return emptyList()
    }

    // endregion

    // region Binimum

    internal fun parseBinimumSearchResults(body: String, query: CleanQuery): BinimumMatch? {
        val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull() ?: return null
        var wordMatch: BinimumMatch? = null
        var lineMatch: BinimumMatch? = null

        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val lyricsUrl = item.optNonNullString("lyricsUrl")?.takeIf { it.startsWith("https://") } ?: continue
            val trackName = item.optNonNullString("track_name").orEmpty()
            val artistName = item.optNonNullString("artist_name").orEmpty()
            val duration = item.optInt("duration", 0)
            if (!isSameTrack(query, trackName, artistName, duration)) continue

            val timing = item.optNonNullString("timing_type").orEmpty()
            val match = BinimumMatch(
                lyricsUrl = lyricsUrl,
                title = trackName.ifBlank { query.title },
                artist = artistName.ifBlank { query.artist },
                durationSec = if (duration > 0) duration else query.durationSec
            )
            if (wordMatch == null && timing.equals("word", ignoreCase = true)) {
                wordMatch = match
            } else if (lineMatch == null && timing.equals("line", ignoreCase = true)) {
                lineMatch = match
            }
        }
        return wordMatch ?: lineMatch
    }

    private suspend fun fetchBinimum(query: CleanQuery): List<LyricsSearchCandidate> {
        if (query.artist.isBlank()) return emptyList()
        val url = BINIMUM_URL.toHttpUrl().newBuilder()
            .addQueryParameter("track", query.title)
            .addQueryParameter("artist", query.artist)
            .apply {
                if (query.album.isNotBlank()) addQueryParameter("album", query.album)
                if (query.durationSec > 0) addQueryParameter("duration", query.durationSec.toString())
            }
            .build()
            .toString()

        val body = httpGetText(url, accept = "application/json") ?: return emptyList()
        val match = parseBinimumSearchResults(body, query) ?: return emptyList()
        val ttml = httpGetText(match.lyricsUrl, accept = "application/ttml+xml") ?: return emptyList()
        val parsed = DesktopLyricsParser.parse(ttml, "Binimum")
        if (!parsed.isSynced && parsed.plainLines.isEmpty()) return emptyList()
        return listOf(
            LyricsSearchCandidate(
                id = "binimum-${match.title.hashCode()}-${match.artist.hashCode()}-${ttml.length}",
                title = match.title,
                artist = match.artist,
                album = query.album,
                durationSec = match.durationSec,
                rawContent = ttml,
                providerName = "Binimum",
                providerId = PROVIDER_BINIMUM,
                isWordSynced = parsed.isWordSynced,
                isSynced = parsed.isSynced
            )
        )
    }

    // endregion

    // region LRCMUX

    internal fun parseLrcmuxPayload(
        body: String,
        fallbackTitle: String,
        fallbackArtist: String,
        fallbackAlbum: String,
        fallbackDurationSec: Int
    ): LyricsSearchCandidate? {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val track = obj.optJSONObject("track")
        val meta = obj.optJSONObject("meta")

        val trackDuration = track?.optInt("duration", 0) ?: 0
        if (fallbackDurationSec > 0 && trackDuration > 0 && abs(trackDuration - fallbackDurationSec) > MAX_DURATION_DIFF_SEC) {
            return null
        }
        if (meta?.optBoolean("instrumental", false) == true) {
            return null
        }

        val lines = obj.optJSONArray("lines") ?: return null
        if (lines.length() == 0) return null

        val sourceName = meta?.optJSONObject("source")?.optNonNullString("name")
        val provider = if (sourceName != null) "LRCMUX · $sourceName" else "LRCMUX"
        val resolvedTitle = track?.optNonNullString("title") ?: fallbackTitle
        val resolvedArtist = track?.optNonNullString("artist") ?: fallbackArtist
        val resolvedDuration = if (trackDuration > 0) trackDuration else fallbackDurationSec

        val isSynced = meta == null || !meta.optNonNullString("level").equals("none", ignoreCase = true)
        if (!isSynced) {
            val plain = buildString {
                for (i in 0 until lines.length()) {
                    val line = lines.optJSONObject(i) ?: continue
                    val text = line.optNonNullString("text")?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        if (isNotEmpty()) append('\n')
                        append(text)
                    }
                }
            }.takeIf { it.isNotBlank() } ?: return null

            return LyricsSearchCandidate(
                id = "lrcmux-${resolvedTitle.hashCode()}-${resolvedArtist.hashCode()}-${plain.length}",
                title = resolvedTitle,
                artist = resolvedArtist,
                album = fallbackAlbum,
                durationSec = resolvedDuration,
                rawContent = plain,
                providerName = provider,
                providerId = PROVIDER_LRCMUX,
                isWordSynced = false,
                isSynced = false
            )
        }

        val syncedLines = mutableListOf<String>()
        for (i in 0 until lines.length()) {
            val line = lines.optJSONObject(i) ?: continue
            val startMs = line.optLong("start", 0L).coerceAtLeast(0L)
            val timestamp = "[${DesktopLyricsParser.formatTimestamp(startMs)}]"
            val words = line.optJSONArray("words")
            if (words == null || words.length() == 0) {
                val text = line.optNonNullString("text")?.trim().orEmpty()
                syncedLines.add(timestamp + text)
            } else {
                val wordBuilder = StringBuilder()
                var prevWordText: String? = null
                for (j in 0 until words.length()) {
                    val word = words.optJSONObject(j) ?: continue
                    if (word.isNull("text")) continue
                    val trimmed = word.optString("text", "").trim()
                    if (trimmed.isEmpty()) continue
                    val wStart = word.optLong("start", startMs).coerceAtLeast(0L)
                    val wEnd = word.optLong("end", 0L).coerceAtLeast(0L)
                    val nextWStart = words.optJSONObject(j + 1)?.optLong("start", -1L)?.takeIf { it >= 0L }

                    if (prevWordText != null && shouldInsertSpaceBetweenTokens(prevWordText, trimmed)) {
                        wordBuilder.append(' ')
                    }
                    wordBuilder.append('<').append(DesktopLyricsParser.formatTimestamp(wStart)).append('>').append(trimmed)
                    if (wEnd > wStart && (nextWStart == null || nextWStart > wEnd)) {
                        wordBuilder.append('<').append(DesktopLyricsParser.formatTimestamp(wEnd)).append('>')
                    }
                    prevWordText = trimmed
                }
                val content = wordBuilder.toString().ifEmpty { line.optNonNullString("text")?.trim().orEmpty() }
                syncedLines.add(timestamp + content)
            }
        }

        val lrc = syncedLines.joinToString("\n").takeIf { it.isNotBlank() } ?: return null
        val parsed = DesktopLyricsParser.parse(lrc, provider)
        return LyricsSearchCandidate(
            id = "lrcmux-${resolvedTitle.hashCode()}-${resolvedArtist.hashCode()}-${lrc.length}",
            title = resolvedTitle,
            artist = resolvedArtist,
            album = fallbackAlbum,
            durationSec = resolvedDuration,
            rawContent = lrc,
            providerName = provider,
            providerId = PROVIDER_LRCMUX,
            isWordSynced = parsed.isWordSynced,
            isSynced = parsed.isSynced
        )
    }

    private suspend fun fetchLrcmux(query: CleanQuery): List<LyricsSearchCandidate> {
        val url = LRCMUX_URL.toHttpUrl().newBuilder()
            .addQueryParameter("title", query.title)
            .addQueryParameter("level", "word")
            .addQueryParameter("format", "json")
            .apply {
                if (query.artist.isNotBlank()) addQueryParameter("artist", query.artist)
                if (query.album.isNotBlank()) addQueryParameter("album", query.album)
                if (query.durationSec > 0) addQueryParameter("duration", query.durationSec.toString())
            }
            .build()
            .toString()

        val body = httpGetText(url, accept = "application/json") ?: return emptyList()
        val candidate = parseLrcmuxPayload(
            body = body,
            fallbackTitle = query.title,
            fallbackArtist = query.artist,
            fallbackAlbum = query.album,
            fallbackDurationSec = query.durationSec
        ) ?: return emptyList()
        return listOf(candidate)
    }

    // endregion

    // region Apple Music · Paxsenix

    internal fun parsePaxsenixPayload(
        body: String,
        title: String,
        artist: String,
        album: String,
        durationSec: Int
    ): LyricsSearchCandidate? {
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val provider = "Apple Music · Paxsenix"

        val ttml = obj.optNonNullString("ttmlContent") ?: obj.optNonNullString("ttml")
        if (ttml != null) {
            val parsed = DesktopLyricsParser.parse(ttml, provider)
            if (parsed.isSynced || parsed.plainLines.isNotEmpty()) {
                return LyricsSearchCandidate(
                    id = "paxsenix-${title.hashCode()}-${artist.hashCode()}-${ttml.length}",
                    title = title,
                    artist = artist,
                    album = album,
                    durationSec = durationSec,
                    rawContent = ttml,
                    providerName = provider,
                    providerId = PROVIDER_PAXSENIX,
                    isWordSynced = parsed.isWordSynced,
                    isSynced = parsed.isSynced
                )
            }
        }

        val elrc = obj.optNonNullString("elrc")
        if (elrc != null) {
            val parsed = DesktopLyricsParser.parse(elrc, provider)
            return LyricsSearchCandidate(
                id = "paxsenix-${title.hashCode()}-${artist.hashCode()}-${elrc.length}",
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                rawContent = elrc,
                providerName = provider,
                providerId = PROVIDER_PAXSENIX,
                isWordSynced = parsed.isWordSynced,
                isSynced = parsed.isSynced
            )
        }

        val content = obj.optJSONArray("content")
        if (obj.optNonNullString("type").equals("Syllable", ignoreCase = true) && content != null) {
            val lrcLines = mutableListOf<String>()
            for (i in 0 until content.length()) {
                val line = content.optJSONObject(i) ?: continue
                val lineTimeMs = line.optLong("timestamp", 0L).coerceAtLeast(0L)
                val isBgLine = line.optBoolean("background", false)
                val mainFormatted = line.optJSONArray("text")
                    ?.let { formatPaxsenixParts(it, lineTimeMs) }
                    .orEmpty()
                val bgFormatted = line.optJSONArray("backgroundText")
                    ?.let { formatPaxsenixParts(it, lineTimeMs) }
                    .orEmpty()

                if (isBgLine) {
                    if (mainFormatted.isNotEmpty()) {
                        lrcLines.add("[${DesktopLyricsParser.formatTimestamp(lineTimeMs)}]")
                        lrcLines.add("[bg:$mainFormatted]")
                    }
                    continue
                }

                if (mainFormatted.isNotEmpty() || bgFormatted.isNotEmpty()) {
                    lrcLines.add("[${DesktopLyricsParser.formatTimestamp(lineTimeMs)}]$mainFormatted")
                    if (bgFormatted.isNotEmpty()) {
                        lrcLines.add("[bg:$bgFormatted]")
                    }
                }
            }
            if (lrcLines.isNotEmpty()) {
                val joined = lrcLines.joinToString("\n")
                val parsed = DesktopLyricsParser.parse(joined, provider)
                return LyricsSearchCandidate(
                    id = "paxsenix-${title.hashCode()}-${artist.hashCode()}-${joined.length}",
                    title = title,
                    artist = artist,
                    album = album,
                    durationSec = durationSec,
                    rawContent = joined,
                    providerName = provider,
                    providerId = PROVIDER_PAXSENIX,
                    isWordSynced = parsed.isWordSynced,
                    isSynced = parsed.isSynced
                )
            }
        }

        val lrc = obj.optNonNullString("lrc")
        if (lrc != null) {
            val parsed = DesktopLyricsParser.parse(lrc, provider)
            return LyricsSearchCandidate(
                id = "paxsenix-${title.hashCode()}-${artist.hashCode()}-${lrc.length}",
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                rawContent = lrc,
                providerName = provider,
                providerId = PROVIDER_PAXSENIX,
                isWordSynced = parsed.isWordSynced,
                isSynced = parsed.isSynced
            )
        }

        val plain = obj.optNonNullString("plain")
        if (plain != null) {
            return LyricsSearchCandidate(
                id = "paxsenix-${title.hashCode()}-${artist.hashCode()}-${plain.length}",
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                rawContent = plain,
                providerName = provider,
                providerId = PROVIDER_PAXSENIX,
                isWordSynced = false,
                isSynced = false
            )
        }
        return null
    }

    private fun formatPaxsenixParts(parts: JSONArray, fallbackLineTimeMs: Long): String {
        val builder = StringBuilder()
        var prevText: String? = null
        var prevIsPart = false

        for (j in 0 until parts.length()) {
            val part = parts.optJSONObject(j) ?: continue
            if (part.isNull("text")) continue
            val wordText = part.optString("text", "")
            if (wordText.isEmpty()) continue
            val startMs = part.optLong("timestamp", fallbackLineTimeMs).coerceAtLeast(0L)
            val endMs = part.optLong("endtime", 0L).coerceAtLeast(0L)
            val nextStartMs = parts.optJSONObject(j + 1)?.optLong("timestamp", -1L)?.takeIf { it >= 0L }

            if (prevText != null && !prevIsPart && shouldInsertSpaceBetweenTokens(prevText, wordText)) {
                builder.append(' ')
            }
            builder.append('<').append(DesktopLyricsParser.formatTimestamp(startMs)).append('>').append(wordText)
            if (endMs > startMs && (nextStartMs == null || nextStartMs > endMs)) {
                builder.append('<').append(DesktopLyricsParser.formatTimestamp(endMs)).append('>')
            }
            prevText = wordText
            prevIsPart = part.optBoolean("part", false)
        }
        return builder.toString().trim()
    }

    private suspend fun fetchPaxsenix(query: CleanQuery, allowHeavyTokenFetch: Boolean): List<LyricsSearchCandidate> {
        if (query.artist.isBlank()) return emptyList()
        val searchTerm = "${query.title.replace(PARENTHESES_REGEX, "")} ${query.artist}".trim()
        val songs = searchAppleCatalog(searchTerm, allowHeavyTokenFetch = allowHeavyTokenFetch) ?: return emptyList()

        var best: LyricsSearchCandidate? = null
        var tried = 0
        for (i in 0 until songs.length()) {
            if (tried >= MAX_APPLE_CANDIDATES) break
            val song = songs.optJSONObject(i) ?: continue
            val attrs = song.optJSONObject("attributes") ?: continue
            val trackName = attrs.optNonNullString("name").orEmpty()
            val artistName = attrs.optNonNullString("artistName").orEmpty()
            val durationSec = (attrs.optLong("durationInMillis", 0L) / 1000L).toInt()
            if (!isSameTrack(query, trackName, artistName, durationSec)) continue

            tried++
            val appleId = song.optNonNullString("id") ?: continue
            val lyricsUrl = PAXSENIX_URL.toHttpUrl().newBuilder()
                .addQueryParameter("id", appleId)
                .build()
                .toString()
            val body = httpGetText(lyricsUrl, accept = "application/json") ?: continue
            val candidate = parsePaxsenixPayload(
                body = body,
                title = trackName.ifBlank { query.title },
                artist = artistName.ifBlank { query.artist },
                album = attrs.optNonNullString("albumName") ?: query.album,
                durationSec = if (durationSec > 0) durationSec else query.durationSec
            ) ?: continue

            if (best == null || (candidate.isWordSynced && !best.isWordSynced) ||
                (candidate.isSynced && !best.isSynced)
            ) {
                best = candidate
            }
            if (best.isWordSynced) break
        }
        return listOfNotNull(best)
    }

    private suspend fun searchAppleCatalog(term: String, allowHeavyTokenFetch: Boolean): JSONArray? {
        val url = APPLE_SEARCH_URL.toHttpUrl().newBuilder()
            .addQueryParameter("term", term)
            .addQueryParameter("types", "songs")
            .addQueryParameter("limit", "10")
            .addQueryParameter("l", "en-US")
            .addQueryParameter("platform", "web")
            .build()
            .toString()

        val token = getAppleToken(forceRefresh = false, allowNetworkFetch = allowHeavyTokenFetch) ?: return null
        val headers = arrayOf(
            "Authorization" to "Bearer $token",
            "Origin" to "https://music.apple.com",
            "Referer" to "https://music.apple.com/"
        )

        var body = httpGetText(url, accept = "application/json", userAgent = BROWSER_USER_AGENT, extraHeaders = headers)
        if (body == null) {
            if (!allowHeavyTokenFetch) return null
            val refreshed = getAppleToken(forceRefresh = true, allowNetworkFetch = true) ?: return null
            val retryHeaders = arrayOf(
                "Authorization" to "Bearer $refreshed",
                "Origin" to "https://music.apple.com",
                "Referer" to "https://music.apple.com/"
            )
            body = httpGetText(url, accept = "application/json", userAgent = BROWSER_USER_AGENT, extraHeaders = retryHeaders)
        }
        if (body == null) return null
        return runCatching {
            JSONObject(body)
                .optJSONObject("results")
                ?.optJSONObject("songs")
                ?.optJSONArray("data")
        }.getOrNull()
    }

    private suspend fun getAppleToken(forceRefresh: Boolean, allowNetworkFetch: Boolean): String? {
        val existing = cachedAppleToken
        if (!forceRefresh && existing != null) return existing

        return appleTokenMutex.withLock {
            if (forceRefresh && existing != null && existing != cachedAppleToken) {
                return@withLock cachedAppleToken
            }
            val tokenFile = runCatching { File(DesktopPaths.cacheDir, "lyrics_apple_token") }.getOrNull()
            if (!forceRefresh) {
                cachedAppleToken?.let { return@withLock it }
                if (tokenFile != null && tokenFile.isFile) {
                    val saved = runCatching { tokenFile.readText().trim() }.getOrNull()
                    if (!saved.isNullOrEmpty()) {
                        cachedAppleToken = saved
                        return@withLock saved
                    }
                }
            }

            if (!allowNetworkFetch) {
                if (!appleTokenWarmupStarted) {
                    appleTokenWarmupStarted = true
                    warmupScope.launch {
                        runCatching { getAppleToken(forceRefresh = false, allowNetworkFetch = true) }
                    }
                }
                return@withLock null
            }

            val html = httpGetText(
                APPLE_WEB_URL,
                accept = "text/html",
                userAgent = BROWSER_USER_AGENT,
                httpClient = tokenClient
            ) ?: return@withLock null
            val scriptPath = APPLE_SCRIPT_REGEX.find(html)?.value ?: return@withLock null
            val jsCode = httpGetText(
                APPLE_WEB_URL + scriptPath,
                accept = "*/*",
                userAgent = BROWSER_USER_AGENT,
                maxBytes = MAX_SCRIPT_BYTES,
                httpClient = tokenClient
            ) ?: return@withLock null
            val jwt = JWT_REGEX.find(jsCode)?.value ?: return@withLock null
            cachedAppleToken = jwt
            if (tokenFile != null) {
                runCatching { tokenFile.writeText(jwt) }
            }
            jwt
        }
    }

    // endregion

    // region HTTP & Matching Helpers

    private suspend fun httpGetText(
        url: String,
        accept: String,
        userAgent: String = USER_AGENT,
        extraHeaders: Array<Pair<String, String>> = emptyArray(),
        maxBytes: Int = MAX_BODY_BYTES,
        httpClient: OkHttpClient = client
    ): String? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept", accept)
        extraHeaders.forEach { (k, v) -> builder.header(k, v) }
        val call = httpClient.newCall(builder.build())
        return suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resumeWithException(e)
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { res ->
                            if (res.code == 401 || res.code == 403 || res.code == 404 || res.code == 429) {
                                if (continuation.isActive) continuation.resume(null)
                                return
                            }
                            if (!res.isSuccessful) {
                                throw IOException("HTTP ${res.code} for $url")
                            }
                            val text = readBoundedBody(res.body, maxBytes)
                            if (continuation.isActive) continuation.resume(text)
                        }
                    } catch (e: Exception) {
                        if (continuation.isActive) {
                            continuation.resumeWithException(e)
                        }
                    }
                }
            })
        }
    }

    private fun readBoundedBody(body: okhttp3.ResponseBody, maxBytes: Int): String? {
        val contentLength = body.contentLength()
        if (contentLength > maxBytes) {
            throw IOException("Lyrics response exceeds limit ($contentLength bytes)")
        }
        val bytes = body.byteStream().use { input ->
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                if (out.size() + read > maxBytes) {
                    throw IOException("Lyrics response exceeds limit ($maxBytes bytes)")
                }
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
        return bytes.toString(Charsets.UTF_8).takeIf { it.isNotBlank() }
    }

    private fun JSONObject.optNonNullString(key: String): String? {
        if (isNull(key)) return null
        val value = optString(key, "")
        if (value.isBlank() || value.equals("null", ignoreCase = true)) return null
        return value
    }

    internal fun shouldInsertSpaceBetweenTokens(prevText: String, nextText: String): Boolean {
        if (prevText.isEmpty() || nextText.isEmpty()) return false
        val prevLast = prevText.last()
        val nextFirst = nextText.first()
        if (prevLast.isWhitespace() || nextFirst.isWhitespace()) return false
        if (nextFirst in ".,!?;:)]}»”’、。！？；：・…〜～—–-%") return false
        if (prevLast in "([{«“‘「『（【《〈") return false
        if (isCjkChar(prevLast) && isCjkChar(nextFirst)) return false
        return true
    }

    private fun isCjkChar(ch: Char): Boolean {
        val block = Character.UnicodeBlock.of(ch)
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B ||
            block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
            block == Character.UnicodeBlock.HIRAGANA ||
            block == Character.UnicodeBlock.KATAKANA ||
            block == Character.UnicodeBlock.KATAKANA_PHONETIC_EXTENSIONS ||
            block == Character.UnicodeBlock.HANGUL_SYLLABLES ||
            block == Character.UnicodeBlock.HANGUL_JAMO ||
            block == Character.UnicodeBlock.CJK_SYMBOLS_AND_PUNCTUATION ||
            block == Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS
    }

    private fun isSameTrack(query: CleanQuery, title: String, artist: String, durationSec: Int): Boolean {
        if (title.isBlank() || artist.isBlank() || query.artist.isBlank()) return false
        if (query.durationSec > 0 && durationSec > 0 && abs(query.durationSec - durationSec) > MAX_DURATION_DIFF_SEC) {
            return false
        }
        val wantedTitle = normalizeWordKey(query.title.replace(PARENTHESES_REGEX, ""))
        val actualTitle = normalizeWordKey(title.replace(PARENTHESES_REGEX, ""))
        if (wantedTitle.isEmpty() || actualTitle.isEmpty()) return false
        if (!wantedTitle.contains(actualTitle) && !actualTitle.contains(wantedTitle)) return false

        val wantedArtist = normalizeWordKey(query.artist)
        val actualArtist = normalizeWordKey(artist)
        return wantedArtist.isNotEmpty() && actualArtist.isNotEmpty() &&
            (wantedArtist.contains(actualArtist) || actualArtist.contains(wantedArtist))
    }

    private fun normalizeWordKey(value: String): String {
        val nfd = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("""\p{Mn}+"""), "")
        return nfd.replace(Regex("""[^\p{L}\p{N}]+"""), "")
    }

    private fun providerPriority(id: String): Int = when (id) {
        PROVIDER_BETTER_LYRICS -> 0
        PROVIDER_PAXSENIX -> 1
        PROVIDER_LYRICS_PLUS -> 2
        PROVIDER_LRCMUX -> 3
        PROVIDER_BINIMUM -> 4
        PROVIDER_LRCLIB -> 5
        else -> 9
    }

    // endregion

    companion object {
        private const val LRCLIB_SEARCH_URL = "https://lrclib.net/api/search"
        private const val BETTER_LYRICS_URL = "https://lyrics-api.boidu.dev/getLyrics"
        private const val LYRICS_PLUS_URL = "https://lyricsplus.binimum.org/v2/lyrics/get"
        private const val BINIMUM_URL = "https://lyrics-api.binimum.org/"
        private const val LRCMUX_URL = "https://api.lrcmux.dev/get"
        private const val PAXSENIX_URL = "https://lyrics.paxsenix.org/apple-music/lyrics"
        private const val APPLE_WEB_URL = "https://beta.music.apple.com"
        private const val APPLE_SEARCH_URL = "https://amp-api.music.apple.com/v1/catalog/us/search"

        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
        private const val USER_AGENT = "PixelPlayerExtended-Desktop/1.1.0 (https://github.com/casha-cashu/PixelPlayerExtended)"

        private const val MAX_BODY_BYTES = 2 * 1024 * 1024
        private const val MAX_SCRIPT_BYTES = 8 * 1024 * 1024
        private const val MAX_DURATION_DIFF_SEC = 5
        private const val MAX_APPLE_CANDIDATES = 2
        private const val AUTO_PROVIDER_BATCH_TIMEOUT_MS = 4_500L
        private const val PICKER_PROVIDER_BATCH_TIMEOUT_MS = 6_500L
        private const val SYNCED_HEDGE_WAIT_MS = 450L

        const val PROVIDER_LRCLIB = "lrclib"
        const val PROVIDER_BETTER_LYRICS = "better_lyrics"
        const val PROVIDER_LYRICS_PLUS = "lyricsplus"
        const val PROVIDER_BINIMUM = "binimum"
        const val PROVIDER_LRCMUX = "lrcmux"
        const val PROVIDER_PAXSENIX = "paxsenix"

        val ALL_PROVIDER_IDS = setOf(
            PROVIDER_LRCLIB,
            PROVIDER_BETTER_LYRICS,
            PROVIDER_LYRICS_PLUS,
            PROVIDER_BINIMUM,
            PROVIDER_LRCMUX,
            PROVIDER_PAXSENIX
        )

        private val AUDIO_EXT_REGEX = Regex("""\.(mp3|m4a|flac|ogg|oga|opus|wav|aac|alac|wma)$""", RegexOption.IGNORE_CASE)
        private val DECORATION_REGEX = Regex(
            """\s*[(\[][^)\]]*(official|lyric|video|audio|visualizer|remaster|hq|hd)[^)\]]*[)\]]""",
            RegexOption.IGNORE_CASE
        )
        private val PARENTHESES_REGEX = Regex("""\s*[(\[][^)\]]*[)\]]""")
        private val APPLE_SCRIPT_REGEX = Regex("""/assets/index[^/"']+\.js""")
        private val JWT_REGEX = Regex("""eyJ[A-Za-z0-9_=-]+\.[A-Za-z0-9_=-]+\.[A-Za-z0-9_=-]+""")
    }
}
