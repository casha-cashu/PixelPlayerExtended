package com.pixel.player.desktop.lyrics

import java.util.regex.Pattern
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.w3c.dom.Node

object DesktopLyricsParser {

    private val LRC_TIME_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val ELRC_WORD_REGEX = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>([^<]+)""")
    private val BG_VOCAL_REGEX = Regex("""\s*\(([^()]{2,})\)\s*$""")
    private val META_TAG_REGEX = Regex("""^\[(ti|ar|al|by|offset|re|ve|length|id|la):.*]$""", RegexOption.IGNORE_CASE)
    private val OFFSET_REGEX = Regex("""^\[offset:([+-]?\d+)]$""", RegexOption.IGNORE_CASE)

    fun parse(
        rawContent: String,
        provider: String? = null,
        syncOffsetMs: Int = 0
    ): ParsedLyrics {
        val trimmed = rawContent.trim()
        if (trimmed.isEmpty()) return ParsedLyrics(rawContent = "", provider = provider, syncOffsetMs = syncOffsetMs)

        if (trimmed.startsWith("<?xml") || trimmed.contains("<tt ") || trimmed.contains("<tt>")) {
            val ttmlLines = parseTtml(trimmed)
            if (ttmlLines.isNotEmpty()) {
                return ParsedLyrics(
                    rawContent = rawContent,
                    syncedLines = fillLineEndTimes(ttmlLines),
                    provider = provider,
                    syncOffsetMs = syncOffsetMs
                )
            }
        }

        val lrcResult = parseLrc(trimmed)
        return if (lrcResult.first.isNotEmpty()) {
            ParsedLyrics(
                rawContent = rawContent,
                syncedLines = fillLineEndTimes(lrcResult.first),
                plainLines = lrcResult.second,
                provider = provider,
                syncOffsetMs = syncOffsetMs
            )
        } else {
            ParsedLyrics(
                rawContent = rawContent,
                plainLines = splitPlainWithTranslations(trimmed),
                provider = provider,
                syncOffsetMs = syncOffsetMs
            )
        }
    }

    private fun parseLrc(content: String): Pair<List<LyricLine>, List<String>> {
        val rawLines = content.replace("\r\n", "\n").split("\n")
        val parsed = mutableListOf<LyricLine>()
        val plain = mutableListOf<String>()

        var i = 0
        while (i < rawLines.size) {
            val raw = rawLines[i].trim()
            if (raw.isEmpty()) {
                i++
                continue
            }
            if (META_TAG_REGEX.matches(raw)) {
                i++
                continue
            }

            val timeMatches = LRC_TIME_REGEX.findAll(raw).toList()
            if (timeMatches.isEmpty()) {
                plain += raw
                i++
                continue
            }

            val body = LRC_TIME_REGEX.replace(raw, "").trim()
            val times = timeMatches.map { toMillis(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }

            // Check if Enhanced LRC word timings exist
            val wordMatches = ELRC_WORD_REGEX.findAll(body).toList()
            val (mainWords, cleanText) = if (wordMatches.isNotEmpty()) {
                var prevEndedWithSpace = true
                val words = wordMatches.mapIndexed { idx, wm ->
                    val start = toMillis(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3])
                    val rawToken = wm.groupValues[4]
                    val startsNew = idx == 0 || rawToken.firstOrNull()?.isWhitespace() == true || prevEndedWithSpace
                    prevEndedWithSpace = rawToken.lastOrNull()?.isWhitespace() == true
                    val tokenText = rawToken.trim()
                    LyricWord(startMs = start, endMs = start, text = tokenText, startsNewWord = startsNew)
                }.filter { it.text.isNotEmpty() }
                val finalized = words.mapIndexed { idx, w ->
                    val nextStart = words.getOrNull(idx + 1)?.startMs ?: (w.startMs + 450L)
                    w.copy(endMs = maxOf(w.startMs + 60L, nextStart))
                }
                finalized to finalized.joinToString(" ") { it.text }
            } else {
                emptyList<LyricWord>() to body
            }

            // Detect trailing "(backing vocal)" ONLY when not already the whole line
            var mainText = cleanText
            var bgText: String? = null
            if (mainWords.isEmpty()) {
                val bgMatch = BG_VOCAL_REGEX.find(mainText)
                if (bgMatch != null && bgMatch.range.first > 0) {
                    bgText = bgMatch.groupValues[1].trim()
                    mainText = mainText.substring(0, bgMatch.range.first).trim()
                }
            }

            // Detect same-timestamp translation lines immediately following
            val primaryTime = times.first()
            var translation: String? = null
            var bgTranslation: String? = null
            while (i + 1 < rawLines.size) {
                val nextRaw = rawLines[i + 1].trim()
                val nextMatches = LRC_TIME_REGEX.findAll(nextRaw).toList()
                if (nextMatches.size == 1) {
                    val nt = toMillis(
                        nextMatches[0].groupValues[1],
                        nextMatches[0].groupValues[2],
                        nextMatches[0].groupValues[3]
                    )
                    val nextBody = LRC_TIME_REGEX.replace(nextRaw, "").trim()
                    if (nt == primaryTime && nextBody.isNotBlank() && !ELRC_WORD_REGEX.containsMatchIn(nextBody)) {
                        if (nextBody.startsWith("(((") || (bgText != null && nextBody.startsWith("(") && nextBody.endsWith(")") && translation != null)) {
                            bgTranslation = nextBody.removePrefix("(").removeSuffix(")").trim()
                        } else if (translation == null) {
                            translation = nextBody
                        }
                        i++
                        continue
                    }
                }
                break
            }

            for (ts in times) {
                parsed += LyricLine(
                    timeMs = ts,
                    endMs = ts,
                    text = mainText,
                    words = if (times.size == 1) mainWords else emptyList(),
                    backgroundText = bgText,
                    translation = translation,
                    backgroundTranslation = bgTranslation
                )
            }
            i++
        }

        return parsed.sortedBy { it.timeMs } to plain
    }

    private fun parseTtml(xml: String): List<LyricLine> = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        val doc = factory.newDocumentBuilder().parse(xml.byteInputStream(Charsets.UTF_8))
        val pNodes = doc.getElementsByTagName("p")
        val lines = mutableListOf<LyricLine>()

        for (i in 0 until pNodes.length) {
            val p = pNodes.item(i) as? Element ?: continue
            val pBegin = parseClockTime(p.getAttribute("begin")) ?: continue
            val pEnd = parseClockTime(p.getAttribute("end")) ?: (pBegin + 2500L)
            val voice = p.getAttribute("ttm:agent").takeIf { it.isNotBlank() }

            val mainWords = mutableListOf<LyricWord>()
            val bgWords = mutableListOf<LyricWord>()
            val plainMain = StringBuilder()
            val plainBg = StringBuilder()
            var lastEndedWithSpace = true

            val children = p.childNodes
            for (j in 0 until children.length) {
                val child = children.item(j)
                when (child.nodeType) {
                    Node.TEXT_NODE -> {
                        val txt = child.nodeValue.orEmpty()
                        if (txt.isNotEmpty()) {
                            plainMain.append(txt)
                            lastEndedWithSpace = txt.last().isWhitespace()
                        }
                    }
                    Node.ELEMENT_NODE -> {
                        val el = child as Element
                        if (el.tagName == "span") {
                            val role = el.getAttribute("ttm:role")
                            if (role.equals("x-bg", ignoreCase = true)) {
                                extractSpanWords(el, bgWords, plainBg)
                            } else if (role.equals("x-translation", ignoreCase = true) || role.equals("x-roman", ignoreCase = true)) {
                                // Handled via plain text fallback if needed
                            } else {
                                val begin = parseClockTime(el.getAttribute("begin"))
                                val end = parseClockTime(el.getAttribute("end"))
                                val txt = el.textContent.orEmpty()
                                if (txt.isNotEmpty()) {
                                    plainMain.append(txt)
                                    val trimmedTxt = txt.trim()
                                    if (trimmedTxt.isNotEmpty() && begin != null) {
                                        mainWords += LyricWord(
                                            startMs = begin,
                                            endMs = maxOf(begin + 40L, end ?: (begin + 280L)),
                                            text = trimmedTxt,
                                            startsNewWord = mainWords.isEmpty() || lastEndedWithSpace || txt.first().isWhitespace()
                                        )
                                    }
                                    lastEndedWithSpace = txt.last().isWhitespace()
                                }
                            }
                        }
                    }
                }
            }

            val mainText = plainMain.toString().replace(Regex("\\s+"), " ").trim()
            val bgText = plainBg.toString().replace(Regex("\\s+"), " ").trim().takeIf { it.isNotEmpty() }
            if (mainText.isEmpty() && bgText == null) continue

            lines += LyricLine(
                timeMs = pBegin,
                endMs = pEnd,
                text = mainText,
                words = mainWords,
                backgroundText = bgText,
                backgroundWords = bgWords,
                voice = voice
            )
        }
        lines.sortedBy { it.timeMs }
    }.getOrDefault(emptyList())

    private fun extractSpanWords(container: Element, outWords: MutableList<LyricWord>, outText: StringBuilder) {
        var lastSpace = true
        val children = container.childNodes
        for (k in 0 until children.length) {
            val child = children.item(k)
            when (child.nodeType) {
                Node.TEXT_NODE -> {
                    val txt = child.nodeValue.orEmpty()
                    if (txt.isNotEmpty()) {
                        outText.append(txt)
                        lastSpace = txt.last().isWhitespace()
                    }
                }
                Node.ELEMENT_NODE -> {
                    val el = child as Element
                    if (el.tagName == "span") {
                        val begin = parseClockTime(el.getAttribute("begin"))
                        val end = parseClockTime(el.getAttribute("end"))
                        val txt = el.textContent.orEmpty()
                        if (txt.isNotEmpty()) {
                            outText.append(txt)
                            val trimmedTxt = txt.trim()
                            if (trimmedTxt.isNotEmpty() && begin != null) {
                                outWords += LyricWord(
                                    startMs = begin,
                                    endMs = maxOf(begin + 40L, end ?: (begin + 280L)),
                                    text = trimmedTxt,
                                    startsNewWord = outWords.isEmpty() || lastSpace || txt.first().isWhitespace()
                                )
                            }
                            lastSpace = txt.last().isWhitespace()
                        }
                    }
                }
            }
        }
    }

    private fun fillLineEndTimes(lines: List<LyricLine>): List<LyricLine> {
        if (lines.isEmpty()) return emptyList()
        return lines.mapIndexed { idx, line ->
            val nextStart = lines.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4000L)
            val lastWordEnd = maxOf(
                line.words.maxOfOrNull { it.endMs } ?: 0L,
                line.backgroundWords.maxOfOrNull { it.endMs } ?: 0L
            )
            val computedEnd = maxOf(line.endMs, nextStart, lastWordEnd, line.timeMs + 100L)
            line.copy(endMs = computedEnd)
        }
    }

    private fun splitPlainWithTranslations(content: String): List<String> =
        content.replace("\r\n", "\n")
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() && !META_TAG_REGEX.matches(it) }

    fun toMillis(min: String, sec: String, frac: String?): Long {
        val m = min.toLongOrNull() ?: 0L
        val s = sec.toLongOrNull() ?: 0L
        val ms = when {
            frac.isNullOrEmpty() -> 0L
            frac.length == 1 -> frac.toLong() * 100L
            frac.length == 2 -> frac.toLong() * 10L
            else -> frac.take(3).toLong()
        }
        return (m * 60_000L) + (s * 1_000L) + ms
    }

    private fun parseClockTime(raw: String): Long? {
        val v = raw.trim()
        if (v.isEmpty()) return null
        if (v.endsWith("s")) {
            return (v.dropLast(1).toDoubleOrNull() ?: return null).times(1000.0).toLong()
        }
        val parts = v.split(":")
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toDoubleOrNull() ?: return null
                h * 3_600_000L + m * 60_000L + (s * 1000.0).toLong()
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toDoubleOrNull() ?: return null
                m * 60_000L + (s * 1000.0).toLong()
            }
            1 -> (parts[0].toDoubleOrNull() ?: return null).times(1000.0).toLong()
            else -> null
        }
    }

    fun clusterWords(words: List<LyricWord>): List<LyricWordCluster> {
        if (words.isEmpty()) return emptyList()
        val clusters = mutableListOf<LyricWordCluster>()
        var current = mutableListOf<LyricWord>()
        var leadingSpace = false

        for (word in words) {
            val prevLast = current.lastOrNull()?.text?.lastOrNull()
            val nextFirst = word.text.firstOrNull()
            val suppressSpace = (prevLast != null && prevLast in "([{«“‘「『（【《〈") ||
                (nextFirst != null && nextFirst in ".,!?;:)]}»”’、。！？；：・…〜～—–-%")
            val splitCjk = current.isNotEmpty() && prevLast != null && nextFirst != null &&
                prevLast.isCjkOrKana() && nextFirst.isCjkOrKana()
            val splitAfterSpace = current.isNotEmpty() && word.startsNewWord

            if (splitAfterSpace || splitCjk) {
                clusters += LyricalClusterBuild(current.toList(), leadingSpace)
                current = mutableListOf()
                leadingSpace = splitAfterSpace && !suppressSpace
            } else if (current.isEmpty()) {
                leadingSpace = false
            }
            current += word
        }
        if (current.isNotEmpty()) {
            clusters += LyricWordCluster(current.toList(), leadingSpace)
        }
        return clusters
    }

    private fun LyricalClusterBuild(words: List<LyricWord>, leadingSpace: Boolean) =
        LyricWordCluster(words = words, hasLeadingSpace = leadingSpace)

    fun Char.isCjkOrKana(): Boolean {
        val block = Character.UnicodeBlock.of(this)
        return block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A ||
            block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_B ||
            block == Character.UnicodeBlock.CJK_COMPATIBILITY_IDEOGRAPHS ||
            block == Character.UnicodeBlock.HIRAGANA ||
            block == Character.UnicodeBlock.KATAKANA ||
            block == Character.UnicodeBlock.KATAKANA_PHONETIC_EXTENSIONS ||
            block == Character.UnicodeBlock.BOPOMOFO
    }

    fun formatTimestamp(ms: Long): String {
        val total = ms.coerceAtLeast(0L)
        val min = total / 60_000L
        val sec = (total % 60_000L) / 1000L
        val cs = (total % 1000L) / 10L
        return String.format(java.util.Locale.ROOT, "%02d:%02d.%02d", min, sec, cs)
    }

    fun stripTranslations(rawContent: String): String {
        val rawLines = rawContent.replace("\r\n", "\n").split("\n")
        val seenTimes = mutableSetOf<Long>()
        return buildString {
            for (line in rawLines) {
                val trimmed = line.trim()
                val match = LRC_TIME_REGEX.find(trimmed)
                if (match != null) {
                    val ts = toMillis(match.groupValues[1], match.groupValues[2], match.groupValues[3])
                    if (!seenTimes.add(ts)) continue
                }
                appendLine(line)
            }
        }.trimEnd()
    }

    fun resolveProviderUri(providerName: String?): String? {
        val name = providerName?.trim()?.lowercase(java.util.Locale.ROOT).orEmpty()
        return when {
            name.isEmpty() || name == "lrclib" -> "https://lrclib.net/"
            "better lyrics" in name -> "https://lyrics-api.boidu.dev/"
            "lyricsplus" in name -> "https://lyricsplus.binimum.org/"
            "binimum" in name -> "https://lyrics-api.binimum.org/"
            "lrcmux" in name -> "https://lrcmux.dev/"
            "paxsenix" in name -> "https://lyrics.paxsenix.org/"
            else -> null
        }
    }
}
