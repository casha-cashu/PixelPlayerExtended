package com.pixel.player.desktop.lyrics

import com.pixel.player.desktop.ui.lyrics.DesktopLyricsClock
import com.pixel.player.desktop.ui.lyrics.DesktopLyricsScrollCascade
import com.pixel.player.desktop.ui.lyrics.resolveActiveLineIndices
import com.pixel.player.desktop.ui.lyrics.resolveDisplayEndTimesMs
import com.pixel.player.desktop.ui.lyrics.resolveWordEmphasisScale
import com.pixel.player.desktop.ui.lyrics.resolveWordEmphasisSwell
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DesktopLyricsParserTest {

    @Test
    fun `parses enhanced lrc word timings and same-timestamp translation`() {
        val raw = """
            [ti:Test]
            [00:01.00]<00:01.00>Put <00:01.40>your <00:01.80>money
            [00:01.00]Положи свои деньги
            [00:03.00]Second line (yeah yeah)
        """.trimIndent()

        val parsed = DesktopLyricsParser.parse(raw, "Better Lyrics")
        assertTrue(parsed.isSynced)
        assertTrue(parsed.isWordSynced)
        assertTrue(parsed.hasTranslation)
        assertEquals(2, parsed.syncedLines.size)
        assertEquals(3, parsed.syncedLines[0].words.size)
        assertTrue(parsed.syncedLines[0].words[1].startsNewWord, "Trailing space on previous ELRC token must start a new word")
        assertTrue(parsed.syncedLines[0].words[2].startsNewWord, "Trailing space on previous ELRC token must start a new word")
        assertEquals("Put your money", parsed.syncedLines[0].text)
        assertEquals("Положи свои деньги", parsed.syncedLines[0].translation)
        assertEquals("Second line", parsed.syncedLines[1].text)
        assertEquals("yeah yeah", parsed.syncedLines[1].backgroundText)

        val stripped = DesktopLyricsParser.stripTranslations(raw)
        val reParsed = DesktopLyricsParser.parse(stripped)
        assertFalse(reParsed.hasTranslation)
    }

    @Test
    fun `preserves syllable joins without inserting bogus spaces`() {
        val raw = "[00:01.00]<00:01.00>Pour<00:01.10>rion<00:01.20>s-<00:01.30>nous <00:01.50>his<00:01.70>toire ?"
        val parsed = DesktopLyricsParser.parse(raw, "LyricsPlus")
        assertEquals("Pourrions-nous histoire ?", parsed.syncedLines[0].text)
        val clusters = DesktopLyricsParser.clusterWords(parsed.syncedLines[0].words)
        assertEquals("Pourrions-nous", clusters[0].text)
        assertEquals("histoire ?", clusters[1].text)
    }

    @Test
    fun `normalizes outer parentheses on backing vocals and parses voice and bg tags`() {
        val ttml = """
            <?xml version="1.0" encoding="utf-8"?>
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="00:00:02.000" end="00:00:05.000" ttm:agent="v1">
                  <span begin="00:00:02.000" end="00:00:03.000">Put your body on my jeans</span>
                  <span ttm:role="x-bg"><span begin="00:00:03.000" end="00:00:04.000">(Put your body </span><span begin="00:00:04.000" end="00:00:04.900">on my jeans)</span></span>
                </p>
              </div></body>
            </tt>
        """.trimIndent()
        val ttmlParsed = DesktopLyricsParser.parse(ttml, "Apple Music · Paxsenix")
        assertEquals("Put your body on my jeans", ttmlParsed.syncedLines[0].backgroundText)
        assertEquals("Put your body on my jeans", DesktopLyricsParser.normalizeBackgroundText("((Put your body on my jeans))"))
        assertEquals("Put your body on my jeans", DesktopLyricsParser.buildWordsText(ttmlParsed.syncedLines[0].backgroundWords))

        val lrcWithTags = """
            [00:10.00]v1:Main line
            [bg:<00:10.50>(Echo <00:11.00>back)]
            [tr:Главная строка]
        """.trimIndent()
        val lrcParsed = DesktopLyricsParser.parse(lrcWithTags, "Better Lyrics")
        assertEquals("v1", lrcParsed.syncedLines[0].voice)
        assertEquals("Main line", lrcParsed.syncedLines[0].text)
        assertEquals("Echo back", lrcParsed.syncedLines[0].backgroundText)
        assertEquals(2, lrcParsed.syncedLines[0].backgroundWords.size)
        assertEquals("Главная строка", lrcParsed.syncedLines[0].translation)
    }

    @Test
    fun `supports single-word spans and preserves overlapping ttml end times`() {
        val ttml = """
            <?xml version="1.0" encoding="utf-8"?>
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="2:31.026" end="2:32.157"><span begin="2:31.026" end="2:32.157">Jeans</span></p>
                <p begin="2:49.757" end="2:51.257"><span begin="2:49.757" end="2:50.100">You </span><span begin="2:50.100" end="2:51.257">make</span></p>
                <p begin="2:49.757" end="2:52.200"><span begin="2:49.757" end="2:50.200">Put </span><span begin="2:50.200" end="2:52.200">your</span></p>
                <p begin="2:54.383" end="2:56.200">
                  <span ttm:role="x-bg"><span begin="2:54.383" end="2:55.631">(Jeans)</span></span>
                  <span begin="2:54.754" end="2:56.200">Body</span>
                </p>
              </div></body>
            </tt>
        """.trimIndent()
        val parsed = DesktopLyricsParser.parse(ttml, "Better Lyrics")
        assertEquals(4, parsed.syncedLines.size)
        assertTrue(parsed.syncedLines[0].hasRealWordTimings, "Single-word TTML span must animate word-by-word")
        assertEquals(152_157L, parsed.syncedLines[0].endMs, "Explicit TTML endMs must not be stretched to next line")
        assertEquals(171_257L, parsed.syncedLines[1].endMs)
        assertEquals(172_200L, parsed.syncedLines[2].endMs)
        assertTrue(parsed.syncedLines[3].hasRealBackgroundWordTimings, "Single-word x-bg span must animate word-by-word")
        assertEquals("Jeans", parsed.syncedLines[3].backgroundText)
    }

    @Test
    fun `clusters cjk characters cleanly and suppresses space before punctuation`() {
        val words = listOf(
            LyricWord(0, 200, "夢", startsNewWord = false),
            LyricWord(200, 400, "を", startsNewWord = false),
            LyricWord(400, 600, "見", startsNewWord = false),
            LyricWord(600, 800, "!", startsNewWord = true)
        )
        val clusters = DesktopLyricsParser.clusterWords(words)
        assertEquals(4, clusters.size)
        assertFalse(clusters.last().hasLeadingSpace)
    }

    @Test
    fun `keeps active lyric line lit through gaps, simultaneous starts, overlaps, and end of song`() {
        val lines = listOf(
            // L0 ends at 26_929, next line starts at 28_032 -> 1.1s gap after last word
            LyricLine(
                timeMs = 25_000L,
                endMs = 26_929L,
                text = "Put your body on my jeans",
                words = listOf(
                    LyricWord(25_000L, 26_929L, "jeans", startsNewWord = true)
                )
            ),
            // L1 & L2 share the same start time (duet) and end at 30_000 / 31_000
            LyricLine(
                timeMs = 28_032L,
                endMs = 30_000L,
                text = "Line A",
                words = listOf(LyricWord(28_032L, 30_000L, "Line A", startsNewWord = true))
            ),
            LyricLine(
                timeMs = 28_032L,
                endMs = 31_000L,
                text = "Line B",
                words = listOf(LyricWord(28_032L, 31_000L, "Line B", startsNewWord = true))
            ),
            // L3 starts at 32_000, ends at 34_500 (overlaps L4 which starts at 33_000)
            LyricLine(
                timeMs = 32_000L,
                endMs = 34_500L,
                text = "Overlap start",
                words = listOf(LyricWord(32_000L, 34_500L, "Overlap start", startsNewWord = true))
            ),
            // L4 is the last line and finishes its last word at 35_000
            LyricLine(
                timeMs = 33_000L,
                endMs = 35_000L,
                text = "Last line",
                words = listOf(LyricWord(33_000L, 35_000L, "Last line", startsNewWord = true))
            )
        )

        val displayEnds = resolveDisplayEndTimesMs(lines)

        // 1. After L0's last word ends (26_929 < eff < 28_032), L0 MUST stay active
        assertEquals(setOf(0), resolveActiveLineIndices(lines, displayEnds, 27_500L))

        // 2. Simultaneous duet lines stay active together even after L1's explicit endMs
        assertEquals(setOf(1, 2), resolveActiveLineIndices(lines, displayEnds, 30_500L))
        assertEquals(setOf(1, 2), resolveActiveLineIndices(lines, displayEnds, 31_500L))

        // 3. Overlapping line stays active alongside L4 until its last word ends at 34_500
        assertEquals(setOf(3, 4), resolveActiveLineIndices(lines, displayEnds, 33_500L))
        assertEquals(setOf(4), resolveActiveLineIndices(lines, displayEnds, 34_600L))

        // 4. Last line stays active after its last word finishes
        assertEquals(setOf(4), resolveActiveLineIndices(lines, displayEnds, 40_000L))

        // Before the first line starts, nothing is active
        assertEquals(emptySet<Int>(), resolveActiveLineIndices(lines, displayEnds, 10_000L))
    }

    @Test
    fun `lyrics clock adjusts pace smoothly on small drift and jumps on seek`() {
        val clock = DesktopLyricsClock(10_000L)
        clock.advanceTo(1_000_000_000L, 1f) // prime lastFrameNanos
        clock.advanceTo(1_100_000_000L, 1f) // +100ms
        assertEquals(10_100L, clock.positionMs)

        // Small negative drift (-40ms) must NOT step backward; pace gently slows
        clock.report(10_060L)
        assertTrue(clock.positionMs >= 10_100L, "Clock must never jump backward on small poll drift")
        clock.advanceTo(1_200_000_000L, 1f)
        assertTrue(clock.positionMs in 10_190L..10_200L, "Clock should catch up gently: ${clock.positionMs}")

        // Large jump (>= 300ms) is a seek and applies immediately
        clock.report(15_000L)
        assertEquals(15_000L, clock.positionMs)
    }

    @Test
    fun `word emphasis scales subtly on short words and fuller on held notes`() {
        assertEquals(0f, resolveWordEmphasisSwell(900L, 1000L, 1200L))
        assertEquals(1f, resolveWordEmphasisScale(900L, 1000L, 1200L))
        assertEquals(0f, resolveWordEmphasisSwell(1200L, 1000L, 1200L))

        val shortMidScale = resolveWordEmphasisScale(1060L, 1000L, 1120L)
        val heldMidScale = resolveWordEmphasisScale(1500L, 1000L, 2000L)
        assertTrue(shortMidScale in 1.01f..1.022f, "Short word scale should be subtle: $shortMidScale")
        assertTrue(heldMidScale in 1.035f..1.05f, "Held word scale should rise smoothly: $heldMidScale")
        assertTrue(heldMidScale > shortMidScale)
    }

    @Test
    fun `scroll cascade trails lines below focus and settles cleanly to zero`() {
        val cascade = DesktopLyricsScrollCascade()
        cascade.focusOn(2)
        cascade.onScroll(frameNanos = 100_000_000L, consumedPx = 40f, velocity = 500f)
        assertTrue(cascade.isMoving)
        val trailingOffset = cascade.offsetPx(index = 5, maxPx = 42f)
        assertTrue(trailingOffset > 0f, "Line below focus must trail the scroll: $trailingOffset")
        assertEquals(0f, cascade.offsetPx(index = 1, maxPx = 42f), 0.01f)

        // Advance well past MAX_TRAILING_LINES * LINE_DELAY_NANOS (210ms)
        cascade.onFrame(frameNanos = 400_000_000L)
        assertFalse(cascade.isMoving)
        assertEquals(0f, cascade.offsetPx(index = 5, maxPx = 42f), 0.01f)
    }

    @Test
    fun `romanizer handles japanese sokuon, particles, compounds, kanji-only lines, chinese, and korean`() {
        val jaLines = DesktopRomanizer.romanizeLines(
            listOf(
                "変に色気あるから困った",
                "鏡よ鏡答えちゃって",
                "革命道中",
                "私は家へ",
                "一人と今日"
            )
        )
        assertEquals("Hen ni iroke aru kara komatta", jaLines[0])
        assertEquals("Kagami yo kagami kotaechatte", jaLines[1])
        assertTrue(jaLines[0]!!.none { it == 'っ' || it == 'ッ' })
        assertTrue(jaLines[1]!!.none { it == 'っ' || it == 'ッ' })
        assertTrue(jaLines[2]!!.contains("kakumei", ignoreCase = true), "Pure kanji in JP song must stay Japanese: ${jaLines[2]}")
        assertTrue(jaLines[3]!!.contains("wa") && jaLines[3]!!.endsWith("e"), "Particles must romanize as wa/e: ${jaLines[3]}")
        assertTrue(jaLines[4]!!.startsWith("Hitori") && jaLines[4]!!.endsWith("kyou"), "Compounds must use overrides: ${jaLines[4]}")

        val katakanaLong = DesktopRomanizer.katakanaToRomaji("コーヒー")
        assertEquals("koohii", katakanaLong)

        // Trailing sokuon must never leak raw `っ` into romaji
        assertFalse(DesktopRomanizer.katakanaToRomaji("あっ").contains('っ'))

        // Chinese erhua & polyphone
        val zh = DesktopRomanizer.romanizeLines(listOf("快乐"))[0]
        assertEquals("Kuai le", zh)

        // Korean assimilation
        val ko = DesktopRomanizer.romanizeLines(listOf("사랑해"))[0]
        assertEquals("Saranghae", ko)
    }
}
