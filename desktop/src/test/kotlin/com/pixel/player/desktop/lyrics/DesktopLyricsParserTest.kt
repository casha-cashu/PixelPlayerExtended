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
        assertEquals("Положи свои деньги", parsed.syncedLines[0].translation)
        assertEquals("Second line", parsed.syncedLines[1].text)
        assertEquals("yeah yeah", parsed.syncedLines[1].backgroundText)

        val stripped = DesktopLyricsParser.stripTranslations(raw)
        val reParsed = DesktopLyricsParser.parse(stripped)
        assertFalse(reParsed.hasTranslation)
    }

    @Test
    fun `parses ttml with word spans and backing vocals`() {
        val ttml = """
            <?xml version="1.0" encoding="utf-8"?>
            <tt xmlns="http://www.w3.org/ns/ttml">
              <body><div>
                <p begin="00:00:02.000" end="00:00:05.000">
                  <span begin="00:00:02.000" end="00:00:03.000">Hello </span>
                  <span begin="00:00:03.000" end="00:00:04.000">world</span>
                  <span ttm:role="x-bg"><span begin="00:00:04.000" end="00:00:04.900">echo</span></span>
                </p>
              </div></body>
            </tt>
        """.trimIndent()

        val parsed = DesktopLyricsParser.parse(ttml, "Apple Music · Paxsenix")
        assertTrue(parsed.isSynced)
        assertTrue(parsed.isWordSynced)
        assertEquals("Hello world", parsed.syncedLines[0].text)
        assertEquals("echo", parsed.syncedLines[0].backgroundText)
        assertEquals(2, parsed.syncedLines[0].words.size)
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
