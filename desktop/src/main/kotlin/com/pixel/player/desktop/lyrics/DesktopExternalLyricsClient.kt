package com.pixel.player.desktop.lyrics

import com.pixel.player.desktop.data.DesktopTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

class DesktopExternalLyricsClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(7, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    suspend fun searchForTrack(
        track: DesktopTrack,
        enabledProviderIds: Set<String> = ALL_PROVIDER_IDS
    ): List<LyricsSearchCandidate> = searchByQuery(
        title = track.title,
        artist = track.artist,
        album = track.album,
        durationSec = (track.durationMs / 1000L).toInt(),
        enabledProviderIds = enabledProviderIds
    )

    suspend fun searchByQuery(
        title: String,
        artist: String?,
        album: String = "",
        durationSec: Int = 0,
        enabledProviderIds: Set<String> = ALL_PROVIDER_IDS
    ): List<LyricsSearchCandidate> = withContext(Dispatchers.IO) {
        val cleanTitle = cleanQuery(title)
        val cleanArtist = cleanQuery(artist.orEmpty())
        if (cleanTitle.isEmpty()) return@withContext emptyList()

        val active = enabledProviderIds.ifEmpty { ALL_PROVIDER_IDS }
        coroutineScope {
            val jobs = buildList {
                if (PROVIDER_LRCLIB in active) {
                    add(async { runCatching { fetchLrclib(cleanTitle, cleanArtist, album, durationSec) }.getOrDefault(emptyList()) })
                }
                if (PROVIDER_BETTER_LYRICS in active) {
                    add(async { runCatching { fetchBetterLyrics(cleanTitle, cleanArtist, album, durationSec) }.getOrDefault(emptyList()) })
                }
                if (PROVIDER_LYRICS_PLUS in active) {
                    add(async { runCatching { fetchLyricsPlus(cleanTitle, cleanArtist, album, durationSec) }.getOrDefault(emptyList()) })
                }
                if (PROVIDER_BINIMUM in active) {
                    add(async { runCatching { fetchBinimum(cleanTitle, cleanArtist, album, durationSec) }.getOrDefault(emptyList()) })
                }
                if (PROVIDER_LRCMUX in active) {
                    add(async { runCatching { fetchLrcmux(cleanTitle, cleanArtist, album, durationSec) }.getOrDefault(emptyList()) })
                }
                if (PROVIDER_PAXSENIX in active) {
                    add(async { runCatching { fetchPaxsenix(cleanTitle, cleanArtist, album, durationSec) }.getOrDefault(emptyList()) })
                }
            }
            jobs.flatMap { it.await() }
                .distinctBy { "${it.providerId}:${it.rawContent.trim().hashCode()}" }
                .sortedWith(
                    compareByDescending<LyricsSearchCandidate> { it.isWordSynced }
                        .thenByDescending { it.isSynced }
                        .thenBy { providerPriority(it.providerId) }
                        .thenBy { if (durationSec > 0 && it.durationSec > 0) kotlin.math.abs(it.durationSec - durationSec) else 999 }
                )
        }
    }

    private fun fetchLrclib(title: String, artist: String, album: String, durationSec: Int): List<LyricsSearchCandidate> {
        val q = enc(listOf(artist, title).filter { it.isNotBlank() }.joinToString(" "))
        val url = "https://lrclib.net/api/search?q=$q"
        val body = httpGet(url) ?: return emptyList()
        val arr = runCatching { JSONArray(body) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val synced = obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                val plain = obj.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
                val content = synced ?: plain ?: continue
                val parsed = DesktopLyricsParser.parse(content, "LRCLIB")
                add(
                    LyricsSearchCandidate(
                        id = "lrclib-${obj.optLong("id")}",
                        title = obj.optString("trackName", title),
                        artist = obj.optString("artistName", artist),
                        album = obj.optString("albumName", album),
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

    private fun fetchBetterLyrics(title: String, artist: String, album: String, durationSec: Int): List<LyricsSearchCandidate> {
        val params = buildList {
            add("s=${enc(title)}")
            if (artist.isNotBlank()) add("a=${enc(artist)}")
            if (album.isNotBlank()) add("al=${enc(album)}")
            if (durationSec > 0) add("d=$durationSec")
        }.joinToString("&")
        val body = httpGet("https://lyrics-api.boidu.dev/getLyrics?$params") ?: return emptyList()
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val ttml = obj.optString("ttml").takeIf { it.isNotBlank() && it != "null" } ?: return emptyList()
        val parsed = DesktopLyricsParser.parse(ttml, "Better Lyrics")
        if (!parsed.isSynced) return emptyList()
        return listOf(
            LyricsSearchCandidate(
                id = "better-${title.hashCode()}-${artist.hashCode()}",
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                rawContent = ttml,
                providerName = "Better Lyrics",
                providerId = PROVIDER_BETTER_LYRICS,
                isWordSynced = parsed.isWordSynced,
                isSynced = true
            )
        )
    }

    private fun fetchLyricsPlus(title: String, artist: String, album: String, durationSec: Int): List<LyricsSearchCandidate> {
        val params = buildList {
            add("title=${enc(title)}")
            if (artist.isNotBlank()) add("artist=${enc(artist)}")
            if (album.isNotBlank()) add("album=${enc(album)}")
            if (durationSec > 0) add("duration=$durationSec")
        }.joinToString("&")
        val body = httpGet("https://lyricsplus.binimum.org/v2/lyrics/get?$params") ?: return emptyList()
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val lyricsArr = obj.optJSONArray("lyrics") ?: return emptyList()
        val lrc = lyricsPlusJsonToElrc(lyricsArr) ?: return emptyList()
        val parsed = DesktopLyricsParser.parse(lrc, "LyricsPlus")
        return listOf(
            LyricsSearchCandidate(
                id = "lyricsplus-${title.hashCode()}-${artist.hashCode()}",
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                rawContent = lrc,
                providerName = "LyricsPlus",
                providerId = PROVIDER_LYRICS_PLUS,
                isWordSynced = parsed.isWordSynced,
                isSynced = parsed.isSynced
            )
        )
    }

    private fun lyricsPlusJsonToElrc(arr: JSONArray): String? {
        if (arr.length() == 0) return null
        val sb = StringBuilder()
        for (i in 0 until arr.length()) {
            val line = arr.optJSONObject(i) ?: continue
            val time = line.optLong("time", -1L)
            if (time < 0L) continue
            val syllabus = line.optJSONArray("syllabus")
            if (syllabus != null && syllabus.length() > 0) {
                sb.append("[${DesktopLyricsParser.formatTimestamp(time)}]")
                for (j in 0 until syllabus.length()) {
                    val s = syllabus.optJSONObject(j) ?: continue
                    val st = s.optLong("time", time)
                    val txt = s.optString("text")
                    if (txt.isNotEmpty()) {
                        sb.append("<${DesktopLyricsParser.formatTimestamp(st)}>$txt")
                    }
                }
                sb.append('\n')
            } else {
                val txt = line.optString("text").trim()
                if (txt.isNotEmpty()) {
                    sb.append("[${DesktopLyricsParser.formatTimestamp(time)}]$txt\n")
                }
            }
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun fetchBinimum(title: String, artist: String, album: String, durationSec: Int): List<LyricsSearchCandidate> {
        val params = buildList {
            add("title=${enc(title)}")
            if (artist.isNotBlank()) add("artist=${enc(artist)}")
            if (album.isNotBlank()) add("album=${enc(album)}")
            if (durationSec > 0) add("duration=$durationSec")
        }.joinToString("&")
        val body = httpGet("https://lyrics-api.binimum.org/?$params") ?: return emptyList()
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val content = obj.optString("ttml").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("lyrics").takeIf { it.isNotBlank() && it != "null" }
            ?: return emptyList()
        val parsed = DesktopLyricsParser.parse(content, "Binimum")
        return listOf(
            LyricsSearchCandidate(
                id = "binimum-${title.hashCode()}-${artist.hashCode()}",
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                rawContent = content,
                providerName = "Binimum",
                providerId = PROVIDER_BINIMUM,
                isWordSynced = parsed.isWordSynced,
                isSynced = parsed.isSynced
            )
        )
    }

    private fun fetchLrcmux(title: String, artist: String, album: String, durationSec: Int): List<LyricsSearchCandidate> {
        val params = buildList {
            add("title=${enc(title)}")
            if (artist.isNotBlank()) add("artist=${enc(artist)}")
            if (album.isNotBlank()) add("album=${enc(album)}")
            if (durationSec > 0) add("duration=$durationSec")
        }.joinToString("&")
        val body = httpGet("https://api.lrcmux.dev/get?$params") ?: return emptyList()
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val content = obj.optString("ttml").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("lrc").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
            ?: return emptyList()
        val parsed = DesktopLyricsParser.parse(content, "LRCMUX")
        return listOf(
            LyricsSearchCandidate(
                id = "lrcmux-${title.hashCode()}-${artist.hashCode()}",
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                rawContent = content,
                providerName = "LRCMUX",
                providerId = PROVIDER_LRCMUX,
                isWordSynced = parsed.isWordSynced,
                isSynced = parsed.isSynced
            )
        )
    }

    private fun fetchPaxsenix(title: String, artist: String, album: String, durationSec: Int): List<LyricsSearchCandidate> {
        val params = buildList {
            add("title=${enc(title)}")
            if (artist.isNotBlank()) add("artist=${enc(artist)}")
        }.joinToString("&")
        val body = httpGet("https://lyrics.paxsenix.org/apple-music/lyrics?$params") ?: return emptyList()
        val obj = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val content = obj.optString("ttml").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("elrc").takeIf { it.isNotBlank() && it != "null" }
            ?: obj.optString("lrc").takeIf { it.isNotBlank() && it != "null" }
            ?: return emptyList()
        val parsed = DesktopLyricsParser.parse(content, "Paxsenix")
        return listOf(
            LyricsSearchCandidate(
                id = "paxsenix-${title.hashCode()}-${artist.hashCode()}",
                title = title,
                artist = artist,
                album = album,
                durationSec = durationSec,
                rawContent = content,
                providerName = "Apple Music · Paxsenix",
                providerId = PROVIDER_PAXSENIX,
                isWordSynced = parsed.isWordSynced,
                isSynced = parsed.isSynced
            )
        )
    }

    private fun httpGet(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body.string().takeIf { it.isNotBlank() }
        }
    }

    private fun cleanQuery(raw: String): String = raw
        .replace(Regex("""\s*\([^)]*(feat|ft|official|video|audio|remaster|explicit)[^)]*\)""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+"""), " ")
        .trim()

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    private fun providerPriority(id: String): Int = when (id) {
        PROVIDER_BETTER_LYRICS -> 0
        PROVIDER_PAXSENIX -> 1
        PROVIDER_LYRICS_PLUS -> 2
        PROVIDER_LRCMUX -> 3
        PROVIDER_BINIMUM -> 4
        PROVIDER_LRCLIB -> 5
        else -> 9
    }

    companion object {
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

        private const val USER_AGENT = "PixelPlayerExtended-Desktop/1.1.0 (https://github.com/casha-cashu/PixelPlayerExtended)"
    }
}
