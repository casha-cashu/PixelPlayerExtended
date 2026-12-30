package com.pixel.player.desktop.lyrics

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit

class DesktopGeminiLyricsClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()

    suspend fun translateLyrics(
        apiKey: String,
        model: String,
        thinkingLevel: String,
        googleSearchEnabled: Boolean,
        targetLanguage: String,
        trackTitle: String,
        trackArtist: String,
        lyrics: ParsedLyrics
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            require(cleanKey.isNotEmpty()) { "Gemini API key is not set" }
            val lang = targetLanguage.trim().ifEmpty { Locale.getDefault().displayLanguage.ifEmpty { "Russian" } }
            val resolvedModel = model.trim().ifEmpty { DEFAULT_MODEL }

            val sourceLines = if (lyrics.isSynced) {
                lyrics.syncedLines.mapIndexed { idx, line ->
                    val bgPart = line.backgroundText?.takeIf { it.isNotBlank() }?.let { " | BG: $it" }.orEmpty()
                    "$idx: ${line.text}$bgPart"
                }
            } else {
                lyrics.plainLines.mapIndexed { idx, line -> "$idx: $line" }
            }
            require(sourceLines.isNotEmpty()) { "No lyrics to translate" }

            val prompt = buildString {
                appendLine("Translate the song lyrics below into $lang so that every line preserves the meaning, mood, rhythm, and syllable feel (singable translation).")
                appendLine("Song: \"$trackTitle\" by \"$trackArtist\".")
                appendLine("Return ONLY a valid JSON array of objects, one per line index, with exact fields:")
                appendLine("""[{"index": 0, "translation": "...", "bgTranslation": ""}]""")
                appendLine("If a line has '| BG: ...', translate the backing vocal into 'bgTranslation'. Do NOT wrap in markdown code fences.")
                appendLine()
                appendLine("Lyrics:")
                sourceLines.forEach { appendLine(it) }
            }

            val root = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", prompt))
                        )
                    )
                )
                val genCfg = JSONObject()
                if (thinkingLevel.uppercase(Locale.ROOT) != "OFF" && thinkingLevel.uppercase(Locale.ROOT) != "MINIMAL") {
                    genCfg.put(
                        "thinkingConfig",
                        JSONObject().put("thinkingLevel", thinkingLevel.uppercase(Locale.ROOT))
                    )
                }
                put("generationConfig", genCfg)
                if (googleSearchEnabled) {
                    put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                }
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/$resolvedModel:generateContent?key=$cleanKey"
            val req = Request.Builder()
                .url(url)
                .post(root.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            val responseBody = client.newCall(req).execute().use { resp ->
                val body = resp.body.string()
                if (!resp.isSuccessful) {
                    error("Gemini HTTP ${resp.code}: ${body.take(240)}")
                }
                body
            }

            val respJson = JSONObject(responseBody)
            val text = respJson
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.let { parts ->
                    buildString {
                        for (i in 0 until parts.length()) {
                            val p = parts.optJSONObject(i) ?: continue
                            if (p.optBoolean("thought", false)) continue
                            val t = p.optString("text")
                            if (t.isNotEmpty()) append(t)
                        }
                    }
                }
                ?.trim()
                ?.removePrefix("```json")
                ?.removePrefix("```")
                ?.removeSuffix("```")
                ?.trim()
                ?: error("Empty Gemini response")

            val translations = JSONArray(text)
            val map = HashMap<Int, Pair<String, String>>()
            for (i in 0 until translations.length()) {
                val obj = translations.optJSONObject(i) ?: continue
                val idx = obj.optInt("index", i)
                val tr = obj.optString("translation").trim()
                val bg = obj.optString("bgTranslation").trim()
                map[idx] = tr to bg
            }

            if (lyrics.isSynced) {
                buildString {
                    lyrics.syncedLines.forEachIndexed { idx, line ->
                        val ts = DesktopLyricsParser.formatTimestamp(line.timeMs)
                        val bodyLine = if (line.hasRealWordTimings) {
                            line.words.joinToString("") { w ->
                                val prefix = if (w.startsNewWord && w != line.words.first()) " " else ""
                                "$prefix<${DesktopLyricsParser.formatTimestamp(w.startMs)}>${w.text}"
                            }
                        } else {
                            line.text + (line.backgroundText?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty())
                        }
                        appendLine("[$ts]$bodyLine")
                        val (tr, bg) = map[idx] ?: ("" to "")
                        if (tr.isNotBlank()) appendLine("[$ts]$tr")
                        if (bg.isNotBlank()) appendLine("[$ts]($bg)")
                    }
                }.trimEnd()
            } else {
                buildString {
                    lyrics.plainLines.forEachIndexed { idx, line ->
                        appendLine(line)
                        val (tr, _) = map[idx] ?: ("" to "")
                        if (tr.isNotBlank()) appendLine(tr)
                    }
                }.trimEnd()
            }
        }
    }

    companion object {
        const val DEFAULT_MODEL = "gemini-3.8-flash"
        val PRESET_MODELS = listOf(
            "gemini-helium" to "Gemini Helium (Fastest)",
            "gemini-3.5-flash-lite" to "Gemini 3.5 Flash Lite (Fastest)",
            "gemini-4-hydrogen" to "Gemini 4 Hydrogen (Balanced)",
            "gemini-3.8-flash" to "Gemini 3.8 Flash (Balanced)",
            "gemini-3.6-flash" to "Gemini 3.6 Flash",
            "gemini-flash-lite-latest" to "Gemini Flash Lite Latest",
            "gemini-flash-latest" to "Gemini Flash Latest",
            "gemini-4-argon" to "Gemini 4 Argon",
            "gemini-4-neon" to "Gemini 4 Neon"
        )
        val THINKING_LEVELS = listOf("MINIMAL", "LOW", "MEDIUM", "HIGH")
    }
}
