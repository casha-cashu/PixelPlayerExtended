package com.pixel.player.desktop.lyrics

import com.atilika.kuromoji.ipadic.Tokenizer
import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType

/**
 * Offline romanization for Japanese (Kuromoji), Chinese (Pinyin4j), and Korean (Hangul decomposition).
 */
object DesktopRomanizer {

    private val jaTokenizer: Tokenizer? by lazy {
        runCatching { Tokenizer() }.getOrNull()
    }

    private val pinyinFormat = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITH_TONE_MARK
        vCharType = HanyuPinyinVCharType.WITH_U_UNICODE
    }

    private val INITIALS = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "",
        "j", "jj", "ch", "k", "t", "p", "h"
    )
    private val VOWELS = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae",
        "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"
    )
    private val FINALS = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l",
        "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "h"
    )

    fun canRomanize(text: String): Boolean = text.any { ch ->
        val b = Character.UnicodeBlock.of(ch)
        b == Character.UnicodeBlock.HIRAGANA ||
            b == Character.UnicodeBlock.KATAKANA ||
            b == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
            b == Character.UnicodeBlock.HANGUL_SYLLABLES
    }

    fun romanize(text: String): String? {
        if (!canRomanize(text)) return null
        val hasKana = text.any {
            val b = Character.UnicodeBlock.of(it)
            b == Character.UnicodeBlock.HIRAGANA || b == Character.UnicodeBlock.KATAKANA
        }
        val hasHangul = text.any { Character.UnicodeBlock.of(it) == Character.UnicodeBlock.HANGUL_SYLLABLES }

        val result = when {
            hasKana -> romanizeJapanese(text)
            hasHangul -> romanizeKorean(text)
            else -> romanizeChinese(text)
        }.trim()
        return result.takeIf { it.isNotEmpty() && it != text }
    }

    private fun romanizeJapanese(text: String): String {
        val tokenizer = jaTokenizer ?: return text
        val tokens = tokenizer.tokenize(text)
        return tokens.joinToString(" ") { tok ->
            val reading = tok.reading?.takeIf { it.isNotBlank() && it != "*" } ?: tok.surface
            katakanaToRomaji(reading)
        }.replace(Regex("\\s+"), " ").trim()
    }

    private fun romanizeChinese(text: String): String = buildString {
        for (ch in text) {
            val p = runCatching { PinyinHelper.toHanyuPinyinStringArray(ch, pinyinFormat) }.getOrNull()
            if (p != null && p.isNotEmpty()) {
                append(p[0]).append(' ')
            } else {
                append(ch)
            }
        }
    }.replace(Regex("\\s+"), " ").trim()

    private fun romanizeKorean(text: String): String = buildString {
        for (ch in text) {
            val code = ch.code
            if (code in 0xAC00..0xD7A3) {
                val base = code - 0xAC00
                val init = base / (21 * 28)
                val vowel = (base % (21 * 28)) / 28
                val fin = base % 28
                append(INITIALS[init]).append(VOWELS[vowel]).append(FINALS[fin])
            } else {
                append(ch)
            }
        }
    }

    private fun katakanaToRomaji(input: String): String {
        val hira = input.map { ch ->
            if (ch in '\u30A1'..'\u30F6') (ch.code - 0x60).toChar() else ch
        }.joinToString("")

        val sb = StringBuilder()
        var i = 0
        while (i < hira.length) {
            if (i + 1 < hira.length) {
                val pair = hira.substring(i, i + 2)
                val mapped = DIGRAPHS[pair]
                if (mapped != null) {
                    sb.append(mapped)
                    i += 2
                    continue
                }
            }
            val ch = hira[i]
            if (ch == 'っ' && i + 1 < hira.length) {
                val next = SINGLE[hira[i + 1]] ?: ""
                if (next.isNotEmpty()) sb.append(next.first())
                i++
                continue
            }
            sb.append(SINGLE[ch] ?: ch)
            i++
        }
        return sb.toString()
    }

    private val DIGRAPHS = mapOf(
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo"
    )

    private val SINGLE = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'を' to "o", 'ん' to "n",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        'ー' to "", '・' to " "
    )
}
