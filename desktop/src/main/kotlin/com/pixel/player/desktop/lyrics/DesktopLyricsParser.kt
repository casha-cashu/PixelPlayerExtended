package com.pixel.player.desktop.lyrics

import org.w3c.dom.Element
import org.w3c.dom.Node
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToLong

object DesktopLyricsParser {

    private val LRC_TIME_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val ELRC_WORD_REGEX = Regex("""<(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?>([^<]*)""")
    private val BG_VOCAL_REGEX = Regex("""\s*\(([^()]{2,})\)\s*$""")
    private val META_TAG_REGEX = Regex("""^\[(ti|ar|al|by|offset|re|ve|length|id|la):.*]$""", RegexOption.IGNORE_CASE)
    private val VOICE_PREFIX_REGEX = Regex("""^v(\d+):\s*""", RegexOption.IGNORE_CASE)
    private val BG_TAG_REGEX = Regex("""^\[bg:(.*)]$""", RegexOption.IGNORE_CASE)
    private val TR_TAG_REGEX = Regex("""^\[tr:(.*)]$""", RegexOption.IGNORE_CASE)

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

    /**
     * Strips redundant outer balanced parentheses pairs from backing vocal text
     * so `(Put your body on my jeans)` and `((Put your body on my jeans))` both
     * normalize cleanly to `Put your body on my jeans` (UI adds a single pair).
     */
    fun normalizeBackgroundText(raw: String): String {
        var s = raw.replace(Regex("\\s+"), " ").trim()
        while (s.length >= 2 && s.startsWith('(') && s.endsWith(')') && isWrappedInSingleOuterParens(s)) {
            s = s.substring(1, s.length - 1).trim()
        }
        return s
    }

    private fun isWrappedInSingleOuterParens(s: String): Boolean {
        var depth = 0
        for (i in s.indices) {
            when (s[i]) {
                '(' -> depth++
                ')' -> {
                    depth--
                    if (depth == 0 && i < s.lastIndex) return false
                    if (depth < 0) return false
                }
            }
        }
        return depth == 0
    }

    private fun stripOuterParensFromWords(words: List<LyricWord>): List<LyricWord> {
        if (words.isEmpty()) return words
        val mutable = words.toMutableList()
        while (mutable.size >= 1) {
            val firstTxt = mutable.first().text
            val lastTxt = mutable.last().text
            if (firstTxt.startsWith('(') && lastTxt.endsWith(')')) {
                val full = buildWordsText(mutable)
                if (isWrappedInSingleOuterParens(full)) {
                    val trimmedFirst = firstTxt.removePrefix("(")
                    if (trimmedFirst.isEmpty()) mutable.removeAt(0)
                    else mutable[0] = mutable[0].copy(text = trimmedFirst)
                    if (mutable.isEmpty()) break
                    val lastIdx = mutable.lastIndex
                    val trimmedLast = mutable[lastIdx].text.removeSuffix(")")
                    if (trimmedLast.isEmpty()) mutable.removeAt(lastIdx)
                    else mutable[lastIdx] = mutable[lastIdx].copy(text = trimmedLast)
                    continue
                }
            }
            break
        }
        return if (mutable.isEmpty()) emptyList() else {
            mutable[0] = mutable[0].copy(startsNewWord = true)
            mutable
        }
    }

    private fun parseElrcWords(body: String): Pair<List<LyricWord>, String> {
        val wordMatches = ELRC_WORD_REGEX.findAll(body).toList()
        if (wordMatches.isEmpty()) return emptyList<LyricWord>() to body

        val collected = mutableListOf<LyricWord>()
        var prevEndedWithSpace = false
        for ((idx, wm) in wordMatches.withIndex()) {
            val start = toMillis(wm.groupValues[1], wm.groupValues[2], wm.groupValues[3])
            var rawToken = wm.groupValues[4]
            if (idx == 0) {
                rawToken = VOICE_PREFIX_REGEX.replace(rawToken, "")
            }
            val tokenText = rawToken.trim()
            if (tokenText.isEmpty()) {
                // Closing timestamp marker like `<00:01.00>Put<00:01.40> <00:01.80>your<00:02.10>`
                if (collected.isNotEmpty()) {
                    val last = collected.last()
                    if (start > last.startMs && last.endMs <= last.startMs) {
                        collected[collected.lastIndex] = last.copy(endMs = start)
                    }
                }
                if (rawToken.any { it.isWhitespace() }) {
                    prevEndedWithSpace = true
                }
                continue
            }
            val startsNew = collected.isEmpty() || rawToken.firstOrNull()?.isWhitespace() == true || prevEndedWithSpace
            prevEndedWithSpace = rawToken.lastOrNull()?.isWhitespace() == true
            collected += LyricWord(startMs = start, endMs = start, text = tokenText, startsNewWord = startsNew)
        }

        val finalized = collected.mapIndexed { idx, w ->
            val resolvedEnd = if (w.endMs > w.startMs) {
                w.endMs
            } else {
                val nextStart = collected.getOrNull(idx + 1)?.startMs ?: (w.startMs + 450L)
                maxOf(w.startMs + 60L, nextStart)
            }
            w.copy(
                endMs = resolvedEnd,
                startsNewWord = if (idx == 0) true else w.startsNewWord
            )
        }
        return finalized to buildWordsText(finalized)
    }

    fun buildWordsText(words: List<LyricWord>): String = buildString {
        words.forEachIndexed { idx, w ->
            if (idx > 0 && w.startsNewWord) append(' ')
            append(w.text)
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

            // Standalone [bg:...] or [tr:...] lines attach to previous parsed line if encountered directly
            val orphanBg = BG_TAG_REGEX.matchEntire(raw)
            if (orphanBg != null && parsed.isNotEmpty()) {
                val (bgWordsRaw, bgCleanRaw) = parseElrcWords(orphanBg.groupValues[1].trim())
                val bgWords = stripOuterParensFromWords(bgWordsRaw)
                val bgText = normalizeBackgroundText(if (bgWords.isNotEmpty()) buildWordsText(bgWords) else bgCleanRaw)
                    .takeIf { it.isNotBlank() }
                if (bgText != null) {
                    val last = parsed.last()
                    parsed[parsed.lastIndex] = last.copy(backgroundText = bgText, backgroundWords = bgWords)
                }
                i++
                continue
            }
            val orphanTr = TR_TAG_REGEX.matchEntire(raw)
            if (orphanTr != null && parsed.isNotEmpty()) {
                val trText = orphanTr.groupValues[1].trim().takeIf { it.isNotBlank() }
                if (trText != null) {
                    val last = parsed.last()
                    parsed[parsed.lastIndex] = last.copy(translation = trText)
                }
                i++
                continue
            }

            val timeMatches = LRC_TIME_REGEX.findAll(raw).toList()
            if (timeMatches.isEmpty()) {
                plain += raw
                i++
                continue
            }

            var body = LRC_TIME_REGEX.replace(raw, "").trim()
            val times = timeMatches.map { toMillis(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }

            var voice: String? = null
            val voiceMatch = VOICE_PREFIX_REGEX.find(body)
            if (voiceMatch != null) {
                voice = "v${voiceMatch.groupValues[1]}"
                body = body.substring(voiceMatch.range.last + 1)
            }

            val (mainWords, cleanText) = parseElrcWords(body)

            // Detect trailing "(backing vocal)" ONLY when not already the whole line and not word-synced
            var mainText = cleanText
            var bgText: String? = null
            var bgWords: List<LyricWord> = emptyList()
            if (mainWords.isEmpty()) {
                val bgMatch = BG_VOCAL_REGEX.find(mainText)
                if (bgMatch != null && bgMatch.range.first > 0) {
                    bgText = normalizeBackgroundText(bgMatch.groupValues[1]).takeIf { it.isNotBlank() }
                    mainText = mainText.substring(0, bgMatch.range.first).trim()
                }
            }

            // Attach immediately following [bg:...], [tr:...], or same-timestamp translation lines
            val primaryTime = times.first()
            var translation: String? = null
            var bgTranslation: String? = null
            while (i + 1 < rawLines.size) {
                val nextRaw = rawLines[i + 1].trim()
                val bgTag = BG_TAG_REGEX.matchEntire(nextRaw)
                if (bgTag != null) {
                    val (bwRaw, btRaw) = parseElrcWords(bgTag.groupValues[1].trim())
                    val bwClean = stripOuterParensFromWords(bwRaw)
                    bgWords = bwClean
                    bgText = normalizeBackgroundText(if (bwClean.isNotEmpty()) buildWordsText(bwClean) else btRaw)
                        .takeIf { it.isNotBlank() }
                    i++
                    continue
                }
                val trTag = TR_TAG_REGEX.matchEntire(nextRaw)
                if (trTag != null) {
                    val tr = trTag.groupValues[1].trim().takeIf { it.isNotBlank() }
                    if (tr != null && translation == null) translation = tr
                    i++
                    continue
                }

                val nextMatches = LRC_TIME_REGEX.findAll(nextRaw).toList()
                if (nextMatches.size == 1) {
                    val nt = toMillis(
                        nextMatches[0].groupValues[1],
                        nextMatches[0].groupValues[2],
                        nextMatches[0].groupValues[3]
                    )
                    val nextBody = LRC_TIME_REGEX.replace(nextRaw, "").trim()
                    if (nt == primaryTime && nextBody.isNotBlank() && !ELRC_WORD_REGEX.containsMatchIn(nextBody)) {
                        val trInner = TR_TAG_REGEX.matchEntire(nextBody)?.groupValues?.get(1)?.trim()
                        val resolvedBody = trInner ?: nextBody
                        if (resolvedBody.startsWith("(((") || (bgText != null && resolvedBody.startsWith("(") && resolvedBody.endsWith(")") && translation != null)) {
                            bgTranslation = normalizeBackgroundText(resolvedBody)
                        } else if (translation == null) {
                            translation = resolvedBody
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
                    backgroundWords = if (times.size == 1) bgWords else emptyList(),
                    translation = translation,
                    backgroundTranslation = bgTranslation,
                    voice = voice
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
                                // Handled via translation pipeline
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
            val cleanBgWords = stripOuterParensFromWords(bgWords)
            val bgText = normalizeBackgroundText(plainBg.toString()).takeIf { it.isNotEmpty() }
            if (mainText.isEmpty() && bgText == null) continue

            lines += LyricLine(
                timeMs = pBegin,
                endMs = pEnd,
                text = mainText,
                words = mainWords,
                backgroundText = bgText,
                backgroundWords = cleanBgWords,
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
            val lastWordEnd = maxOf(
                line.words.maxOfOrNull { it.endMs } ?: 0L,
                line.backgroundWords.maxOfOrNull { it.endMs } ?: 0L
            )
            val computedEnd = if (line.endMs > line.timeMs) {
                // Preserve explicit TTML <p end="..."> so overlapping lines & silent gaps match mobile.
                maxOf(line.endMs, lastWordEnd, line.timeMs + 100L)
            } else {
                val nextStart = lines.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4000L)
                maxOf(nextStart, lastWordEnd, line.timeMs + 100L)
            }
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
            return (v.dropLast(1).toDoubleOrNull() ?: return null).times(1000.0).roundToLong()
        }
        val parts = v.split(":")
        return when (parts.size) {
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toDoubleOrNull() ?: return null
                h * 3_600_000L + m * 60_000L + (s * 1000.0).roundToLong()
            }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toDoubleOrNull() ?: return null
                m * 60_000L + (s * 1000.0).roundToLong()
            }
            1 -> (parts[0].toDoubleOrNull() ?: return null).times(1000.0).roundToLong()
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
                clusters += LyricWordCluster(current.toList(), leadingSpace)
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
                if (TR_TAG_REGEX.matches(trimmed)) continue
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
