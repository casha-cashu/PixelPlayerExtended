package com.pixel.player.desktop.lyrics

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DesktopExternalLyricsClientTest {

    private val client = DesktopExternalLyricsClient()

    @Test
    fun `better lyrics candidate urls put s+a+d before s+a+d+al and s+a`() {
        val query = DesktopExternalLyricsClient.CleanQuery(
            title = "jeans",
            artist = "2hollis",
            album = "jeans - Single",
            durationSec = 199
        )
        val urls = client.buildBetterLyricsCandidateUrls(query)
        assertEquals(3, urls.size)
        assertTrue(urls[0].contains("s=jeans") && urls[0].contains("a=2hollis") && urls[0].contains("d=199") && !urls[0].contains("al="))
        assertTrue(urls[1].contains("al="))
        assertTrue(!urls[2].contains("d=") && !urls[2].contains("al="))
    }

    @Test
    fun `binimum selects word-synced result over line-synced and filters mismatched tracks`() {
        val json = """
            {
              "results": [
                {
                  "track_name": "Wrong Song",
                  "artist_name": "Other Artist",
                  "duration": 181,
                  "timing_type": "word",
                  "lyricsUrl": "https://lrc.red/s/WRONG"
                },
                {
                  "track_name": "jeans",
                  "artist_name": "2hollis",
                  "duration": 181,
                  "timing_type": "line",
                  "lyricsUrl": "https://lrc.red/s/LINE"
                },
                {
                  "track_name": "jeans",
                  "artist_name": "2hollis",
                  "duration": 181,
                  "timing_type": "word",
                  "lyricsUrl": "https://lrc.red/s/WORD"
                }
              ]
            }
        """.trimIndent()
        val query = DesktopExternalLyricsClient.CleanQuery("jeans", "2hollis", "", 181)
        val match = client.parseBinimumSearchResults(json, query)
        assertNotNull(match)
        assertEquals("https://lrc.red/s/WORD", match!!.lyricsUrl)

        val mismatchedQuery = DesktopExternalLyricsClient.CleanQuery("jeans", "2hollis", "", 220)
        assertNull(client.parseBinimumSearchResults(json, mismatchedQuery))
    }

    @Test
    fun `lyricsplus parses word payload with background vocals and explicit end timestamps`() {
        val wordJson = """
            {
              "type": "Word",
              "lyrics": [
                {
                  "time": 1000,
                  "syllabus": [
                    {"time": 1000, "duration": 400, "text": "Put ", "isBackground": false},
                    {"time": 1500, "duration": 600, "text": "jeans", "isBackground": false},
                    {"time": 1600, "duration": 500, "text": "(oh)", "isBackground": true}
                  ]
                }
              ]
            }
        """.trimIndent()
        val word = client.parseLyricsPlusPayload(wordJson, "jeans", "2hollis", "", 181)
        assertNotNull(word)
        assertTrue(word!!.isWordSynced)
        assertTrue(word.isSynced)
        val parsed = DesktopLyricsParser.parse(word.rawContent, word.providerName)
        assertEquals(1400L, parsed.syncedLines[0].words[0].endMs)
        assertEquals("oh", parsed.syncedLines[0].backgroundText)

        val lineJson = """
            {
              "type": "Line",
              "lyrics": [
                {"time": 2000, "text": "Line synced row"}
              ]
            }
        """.trimIndent()
        val line = client.parseLyricsPlusPayload(lineJson, "Test", "Artist", "", 120)
        assertNotNull(line)
        assertTrue(line!!.isSynced)
        assertFalse(line.isWordSynced)
    }

    @Test
    fun `lrcmux parses word-synced json with source name and rejects instrumental or duration mismatch`() {
        val json = """
            {
              "track": {"title": "jeans", "artist": "2hollis", "duration": 181},
              "meta": {"level": "word", "instrumental": false, "source": {"name": "Apple"}},
              "lines": [
                {
                  "start": 1000,
                  "text": "Put your",
                  "words": [
                    {"start": 1000, "end": 1350, "text": "Put"},
                    {"start": 1400, "end": 1900, "text": "your"}
                  ]
                }
              ]
            }
        """.trimIndent()
        val candidate = client.parseLrcmuxPayload(json, "jeans", "2hollis", "", 181)
        assertNotNull(candidate)
        assertEquals("LRCMUX · Apple", candidate!!.providerName)
        assertTrue(candidate.isWordSynced)
        val parsed = DesktopLyricsParser.parse(candidate.rawContent, candidate.providerName)
        assertEquals(1350L, parsed.syncedLines[0].words[0].endMs)

        // Duration mismatch rejected
        assertNull(client.parseLrcmuxPayload(json, "jeans", "2hollis", "", 210))

        // Instrumental rejected
        val instrumental = json.replace("\"instrumental\": false", "\"instrumental\": true")
        assertNull(client.parseLrcmuxPayload(instrumental, "jeans", "2hollis", "", 181))
    }

    @Test
    fun `paxsenix parses ttmlContent, syllable content, elrc, lrc, and plain payloads`() {
        val ttmlPayload = """
            {
              "ttmlContent": "<tt xmlns=\"http://www.w3.org/ns/ttml\"><body><div><p begin=\"0:01.000\" end=\"0:03.000\"><span begin=\"0:01.000\" end=\"0:02.000\">Hello </span><span begin=\"0:02.000\" end=\"0:03.000\">world</span></p></div></body></tt>"
            }
        """.trimIndent()
        val fromTtml = client.parsePaxsenixPayload(ttmlPayload, "Hello", "Artist", "", 180)
        assertNotNull(fromTtml)
        assertTrue(fromTtml!!.isWordSynced)
        assertEquals("Apple Music · Paxsenix", fromTtml.providerName)

        val syllablePayload = """
            {
              "type": "Syllable",
              "content": [
                {
                  "timestamp": 1000,
                  "background": false,
                  "text": [
                    {"timestamp": 1000, "endtime": 1200, "text": "Hel", "part": true},
                    {"timestamp": 1200, "endtime": 1600, "text": "lo", "part": false}
                  ],
                  "backgroundText": [
                    {"timestamp": 1300, "endtime": 1700, "text": "yeah", "part": false}
                  ]
                }
              ]
            }
        """.trimIndent()
        val fromSyllable = client.parsePaxsenixPayload(syllablePayload, "Hello", "Artist", "", 180)
        assertNotNull(fromSyllable)
        assertTrue(fromSyllable!!.isWordSynced)
        val parsedSyl = DesktopLyricsParser.parse(fromSyllable.rawContent, fromSyllable.providerName)
        assertEquals("Hello", parsedSyl.syncedLines[0].text)
        assertEquals("yeah", parsedSyl.syncedLines[0].backgroundText)

        val lrcPayload = """{"lrc": "[00:01.00]Simple line"}"""
        val fromLrc = client.parsePaxsenixPayload(lrcPayload, "Hello", "Artist", "", 180)
        assertNotNull(fromLrc)
        assertTrue(fromLrc!!.isSynced)
        assertFalse(fromLrc.isWordSynced)

        val plainPayload = """{"plain": "Just plain text"}"""
        val fromPlain = client.parsePaxsenixPayload(plainPayload, "Hello", "Artist", "", 180)
        assertNotNull(fromPlain)
        assertFalse(fromPlain!!.isSynced)
    }

    @Test
    fun `elrc parser preserves explicit closing word timestamps`() {
        val raw = "[00:01.00]<00:01.00>Put<00:01.40> <00:01.80>your<00:02.10>"
        val parsed = DesktopLyricsParser.parse(raw, "LyricsPlus")
        assertEquals(2, parsed.syncedLines[0].words.size)
        assertEquals(1_000L, parsed.syncedLines[0].words[0].startMs)
        assertEquals(1_400L, parsed.syncedLines[0].words[0].endMs)
        assertEquals(1_800L, parsed.syncedLines[0].words[1].startMs)
        assertEquals(2_100L, parsed.syncedLines[0].words[1].endMs)
        assertTrue(parsed.syncedLines[0].words[1].startsNewWord)
    }
}
