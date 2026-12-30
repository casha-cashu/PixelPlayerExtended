package com.pixel.player.desktop.lyrics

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
}
