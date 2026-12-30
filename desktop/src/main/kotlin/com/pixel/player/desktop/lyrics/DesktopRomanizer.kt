package com.pixel.player.desktop.lyrics

import com.atilika.kuromoji.ipadic.Tokenizer
import net.sourceforge.pinyin4j.PinyinHelper
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType
import java.util.Locale

/**
 * Pure-JVM 1:1 port of Android `MultiLangRomanizer.kt`:
 * - Japanese via Kuromoji IPADIC with compound/particle overrides, joining katakana BEFORE
 *   Hepburn conversion so sokuon (`っ`/`ッ`) doubles the following consonant (`困った` -> `komatta`,
 *   NEVER `komaっ ta`!).
 * - Chinese via Pinyin4j with context map, polyphone overrides, and erhua (`儿`).
 * - Korean via full Hangul Jamo decomposition with batchim assimilation rules.
 * - Devanagari & Gurmukhi Brahmic script transliteration with inherent-vowel silencing.
 */
object DesktopRomanizer {

    private val jaTokenizer: Tokenizer? by lazy {
        runCatching { Tokenizer() }.getOrNull()
    }

    private val PINYIN_OUTPUT_FORMAT = HanyuPinyinOutputFormat().apply {
        caseType = HanyuPinyinCaseType.LOWERCASE
        toneType = HanyuPinyinToneType.WITHOUT_TONE
        vCharType = HanyuPinyinVCharType.WITH_U_UNICODE
    }

    private val WHITESPACE_RUN_REGEX = Regex("""\s+""")
    private val JAPANESE_N_BEFORE_BP_REGEX = Regex("n(?=[bp])")
    private const val MIN_KANA_SHARE = 0.2f

    private const val DEVANAGARI_BLOCK = 0x0900
    private const val GURMUKHI_BLOCK = 0x0A00
    private const val GYA = "ज्ञ"
    private const val ADDAK = '\u0A71'
    private const val NUKTA_OFFSET = 0x3C
    private const val ZERO_WIDTH_NON_JOINER = '\u200C'
    private const val ZERO_WIDTH_JOINER = '\u200D'
    private val VOWEL_SIGN_OFFSETS = 0x3E..0x4D

    private fun isKana(ch: Char): Boolean = ch in '\u3041'..'\u3096' || ch in '\u30A1'..'\u30FA'
    private fun isHan(ch: Char): Boolean = ch in '\u4E00'..'\u9FFF'
    private fun isJapanese(text: String): Boolean = text.any(::isKana)
    private fun isChinese(text: String): Boolean = text.any(::isHan)
    private fun isKorean(text: String): Boolean = text.any { it in '\uAC00'..'\uD7A3' }
    private fun isHindi(text: String): Boolean = text.any { it in '\u0900'..'\u097F' }
    private fun isPunjabi(text: String): Boolean = text.any { it in '\u0A00'..'\u0A7F' }

    fun canRomanize(text: String): Boolean = text.any { ch ->
        isKana(ch) ||
            isHan(ch) ||
            ch in '\uAC00'..'\uD7A3' ||
            ch in '\u0900'..'\u097F' ||
            ch in '\u0A00'..'\u0A7F'
    }

    /**
     * Song-level romanization matching Android `MultiLangRomanizer.romanizeLines`:
     * decides Japanese vs Chinese once across all lines so pure-kanji lines inside a Japanese
     * song (e.g. `革命道中`) are romanized as Japanese instead of Mandarin Pinyin!
     */
    fun romanizeLines(lines: List<String>): List<String?> {
        if (lines.isEmpty()) return emptyList()
        val songIsJapanese = isMostlyJapanese(lines)
        return lines.map { romanizeLine(it, songIsJapanese) }
    }

    fun romanize(text: String): String? = romanizeLine(text, isMostlyJapanese(listOf(text)))

    private fun romanizeLine(line: String, inJapaneseLyrics: Boolean): String? {
        if (line.isBlank() || !canRomanize(line)) return null
        val japanese = if (inJapaneseLyrics) isJapanese(line) || isChinese(line) else isMostlyJapanese(listOf(line))
        val raw = when {
            japanese -> romanizeJapanese(line)
            isChinese(line) -> romanizeChinese(line)
            isKorean(line) -> romanizeKorean(line)
            isHindi(line) -> romanizeBrahmic(line, DEVANAGARI_BLOCK, DEVANAGARI_ROMAJI_MAP)
            isPunjabi(line) -> romanizeBrahmic(line, GURMUKHI_BLOCK, GURMUKHI_ROMAJI_MAP)
            else -> null
        }
        return raw?.capitalizeFirstLetter()?.trim()?.takeIf { it.isNotEmpty() && it != line }
    }

    private fun isMostlyJapanese(lines: List<String>): Boolean {
        var kana = 0
        var han = 0
        for (line in lines) {
            for (ch in line) {
                if (isKana(ch)) kana++ else if (isHan(ch)) han++
            }
        }
        return kana > 0 && kana >= (kana + han) * MIN_KANA_SHARE
    }

    fun romanizeJapanese(japaneseText: String): String? {
        val tokenizer = jaTokenizer ?: return if (isChinese(japaneseText)) null else katakanaToRomaji(japaneseText)
        return runCatching {
            val tokens = tokenizer.tokenize(japaneseText)
            val readings = mutableListOf<Triple<String, String, String>>()
            var i = 0
            while (i < tokens.size) {
                val token = tokens[i]
                val next = tokens.getOrNull(i + 1)

                when {
                    token.surface == "一" && next?.surface == "人" -> {
                        readings += Triple("ヒトリ", "名詞", "一般"); i += 2; continue
                    }
                    token.surface == "二" && next?.surface == "人" -> {
                        readings += Triple("フタリ", "名詞", "一般"); i += 2; continue
                    }
                    token.surface == "今日" -> {
                        readings += Triple("キョウ", "名詞", "一般"); i++; continue
                    }
                    token.surface == "明日" -> {
                        readings += Triple("アシタ", "名詞", "一般"); i++; continue
                    }
                    token.surface == "昨日" -> {
                        readings += Triple("キノウ", "名詞", "一般"); i++; continue
                    }
                }

                val pos1 = token.partOfSpeechLevel1 ?: ""
                val pos2 = token.partOfSpeechLevel2 ?: ""
                val surface = token.surface ?: ""
                val reading = token.reading?.takeIf { it.isNotBlank() && it != "*" }

                val kata = when {
                    pos1 == "助詞" -> when (surface) {
                        "は" -> "ワ"
                        "へ" -> "エ"
                        "を" -> "オ"
                        else -> reading ?: surface
                    }
                    else -> reading ?: surface
                }
                readings += Triple(kata, pos1, pos2)
                i++
            }

            // Join katakana BEFORE converting to romaji so sokuon (`ッ`/`っ`) doubles the next
            // consonant across token boundaries (e.g. `コマッ` + `タ` -> `コマッタ` -> `komatta`)!
            val kataBuf = StringBuilder()
            readings.forEachIndexed { idx, (kata, pos1, pos2) ->
                val prevKata = readings.getOrNull(idx - 1)?.first ?: ""
                val prevEndsWithSokuon = prevKata.endsWith('ッ') || prevKata.endsWith('っ')
                val noSpace = idx == 0 ||
                    prevEndsWithSokuon ||
                    pos1 == "助動詞" ||
                    pos2 == "接尾" ||
                    pos1 == "記号" ||
                    pos2 == "非自立"
                if (!noSpace) kataBuf.append(' ')
                kataBuf.append(kata)
            }

            val katakanaText = WHITESPACE_RUN_REGEX.replace(kataBuf.toString(), " ").trim()
            val latin = katakanaToRomaji(katakanaText)
            WHITESPACE_RUN_REGEX.replace(
                JAPANESE_N_BEFORE_BP_REGEX.replace(latin, "m"),
                " "
            ).trim()
        }.getOrNull()
    }

    internal fun katakanaToRomaji(input: String): String {
        val hira = input.map { ch ->
            if (ch in '\u30A1'..'\u30F6') (ch.code - 0x60).toChar() else ch
        }.joinToString("")

        val sb = StringBuilder(hira.length * 2)
        var i = 0
        while (i < hira.length) {
            val ch = hira[i]
            // Sokuon (`っ`/`ッ`): peek past optional spaces to double the next consonant.
            if (ch == 'っ' || ch == 'ッ') {
                var k = i + 1
                while (k < hira.length && hira[k].isWhitespace()) k++
                if (k < hira.length) {
                    val nextRomaji = matchDigraph(hira, k)?.first ?: SINGLE[hira[k]] ?: ""
                    if (nextRomaji.isNotEmpty()) {
                        val consonant = if (nextRomaji.startsWith("ch")) 't' else nextRomaji.first()
                        if (consonant in 'a'..'z') sb.append(consonant)
                    }
                    // Skip any whitespace between sokuon and following kana so `komatta` stays joined
                    i = k
                    continue
                }
                // Trailing glottal stop: drop cleanly rather than leaking raw `っ` into romaji
                i++
                continue
            }

            // Long vowel mark (`ー`): prolong the previous Latin vowel
            if (ch == 'ー') {
                val lastVowel = sb.lastOrNull()?.takeIf { it in "aeiou" }
                if (lastVowel != null) sb.append(lastVowel)
                i++
                continue
            }

            val digraph = matchDigraph(hira, i)
            if (digraph != null) {
                sb.append(digraph.first)
                i += digraph.second
                continue
            }

            sb.append(SINGLE[ch] ?: ch)
            i++
        }
        return sb.toString()
    }

    private fun matchDigraph(hira: String, index: Int): Pair<String, Int>? {
        if (index + 1 >= hira.length) return null
        val pair = hira.substring(index, index + 2)
        val mapped = DIGRAPHS[pair] ?: return null
        return mapped to 2
    }

    fun romanizeChinese(text: String): String? = runCatching {
        val format = PINYIN_OUTPUT_FORMAT
        val length = text.length
        val sb = StringBuilder(length * 4)
        var idx = 0

        while (idx < length) {
            val c = text[idx]
            val next = if (idx + 1 < length) text[idx + 1] else null
            val prev = if (idx > 0) text[idx - 1] else null
            val isHanChar = c in '\u4E00'..'\u9FA5'

            when {
                next == '儿' && isHanChar && c != '儿' -> {
                    val base = getPinyin(c, format, prevChar = prev)
                    val erhua = when {
                        base.endsWith("ng") -> base.substring(0, base.length - 2) + "r"
                        base.endsWith("n") -> base.substring(0, base.length - 1) + "r"
                        base.endsWith("r") -> base
                        else -> base + "r"
                    }
                    sb.append(erhua).append(' ')
                    idx += 2
                }
                isHanChar -> {
                    sb.append(getPinyin(c, format, prevChar = prev)).append(' ')
                    idx++
                }
                else -> {
                    sb.append(c)
                    idx++
                }
            }
        }
        WHITESPACE_RUN_REGEX.replace(sb.toString(), " ").trim()
    }.getOrNull()

    private fun getPinyin(c: Char, format: HanyuPinyinOutputFormat, prevChar: Char? = null): String {
        prevChar?.let { prev -> CONTEXT_PINYIN[prev]?.get(c)?.let { return it } }
        POLYPHONE_OVERRIDE[c]?.let { return it }
        return runCatching {
            PinyinHelper.toHanyuPinyinStringArray(c, format)
                ?.firstOrNull()
                ?.trimEnd('0', '1', '2', '3', '4', '5')
                ?: c.toString()
        }.getOrDefault(c.toString())
    }

    fun romanizeKorean(text: String): String {
        val sb = StringBuilder()
        var prevFinal: String? = null
        for (i in text.indices) {
            val ch = text[i]
            if (ch in '\uAC00'..'\uD7A3') {
                val base = ch.code - 0xAC00
                val choIdx = base / (21 * 28)
                val jungIdx = (base % (21 * 28)) / 28
                val jongIdx = base % 28

                val choChar = (0x1100 + choIdx).toChar().toString()
                val jungChar = (0x1161 + jungIdx).toChar().toString()
                val jongChar = if (jongIdx == 0) null else (0x11A7 + jongIdx).toChar().toString()

                val joined = prevFinal?.let { HANGUL_JONG[it + choChar] }
                if (joined != null) {
                    sb.append(joined)
                } else {
                    if (prevFinal != null) sb.append(HANGUL_JONG[prevFinal] ?: prevFinal)
                    sb.append(HANGUL_CHO[choChar] ?: choChar)
                }
                sb.append(HANGUL_JUNG[jungChar] ?: jungChar)
                prevFinal = jongChar
            } else {
                if (prevFinal != null) {
                    sb.append(HANGUL_JONG[prevFinal] ?: prevFinal)
                    prevFinal = null
                }
                sb.append(ch)
            }
        }
        if (prevFinal != null) sb.append(HANGUL_JONG[prevFinal] ?: prevFinal)
        return sb.toString()
    }

    private enum class BrahmicSound { CONSONANT, VOWEL, INHERENT_VOWEL, SILENT_VOWEL, SIGN }

    private fun romanizeBrahmic(text: String, blockStart: Int, letters: Map<String, String>): String {
        val line = text.filterNot { it == ZERO_WIDTH_NON_JOINER || it == ZERO_WIDTH_JOINER }
        val out = StringBuilder(line.length * 2)
        val latin = ArrayList<String>()
        val sounds = ArrayList<BrahmicSound>()

        fun latinAt(index: Int, length: Int): String? = letters[line.substring(index, index + length)]
        fun offsetAt(index: Int): Int = line.getOrNull(index)?.let { it.code - blockStart } ?: -1
        fun add(sound: BrahmicSound, spelling: String) {
            sounds += sound
            latin += spelling
        }
        fun endWord() {
            silenceInherentVowels(sounds, latin)
            latin.forEach(out::append)
            sounds.clear()
            latin.clear()
        }

        var index = 0
        while (index < line.length) {
            val offset = offsetAt(index)
            var length = 1
            when (offset) {
                in 0x15..0x39, in 0x58..0x5F -> {
                    if (line.startsWith(GYA, index)) length = GYA.length
                    else if (offsetAt(index + 1) == NUKTA_OFFSET) length = 2
                    add(BrahmicSound.CONSONANT, latinAt(index, length) ?: latinAt(index, 1) ?: line[index].toString())
                    if (offsetAt(index + length) !in VOWEL_SIGN_OFFSETS) add(BrahmicSound.INHERENT_VOWEL, "a")
                }
                in 0x05..0x14, in 0x3E..0x4C, 0x72, 0x73 ->
                    add(BrahmicSound.VOWEL, latinAt(index, 1) ?: line[index].toString())
                0x4D, NUKTA_OFFSET, 0x3D -> Unit
                in 0x00..0x03, 0x70, 0x71 ->
                    if (line[index] == ADDAK) {
                        val doubled = if (index + 1 < line.length) latinAt(index + 1, 1)?.take(1) else null
                        add(BrahmicSound.SIGN, doubled.orEmpty())
                    } else {
                        add(BrahmicSound.SIGN, latinAt(index, 1).orEmpty())
                    }
                else -> {
                    endWord()
                    out.append(latinAt(index, 1) ?: line[index].toString())
                }
            }
            index += length
        }
        endWord()
        return out.toString()
    }

    private fun silenceInherentVowels(sounds: MutableList<BrahmicSound>, latin: MutableList<String>) {
        fun isVowel(index: Int) =
            sounds.getOrNull(index) == BrahmicSound.VOWEL || sounds.getOrNull(index) == BrahmicSound.INHERENT_VOWEL
        fun isConsonant(index: Int) = sounds.getOrNull(index) == BrahmicSound.CONSONANT

        for (index in sounds.indices.reversed()) {
            if (sounds[index] != BrahmicSound.INHERENT_VOWEL) continue
            val silent = if (index == sounds.lastIndex) {
                val carriesCluster = isConsonant(index - 2) &&
                    (latin[index - 1] == "y" || latin[index - 1] == "v" ||
                        latin[index - 1] == "r" && (latin[index - 2] == "t" || latin[index - 2] == "d"))
                !carriesCluster && (0 until index).any(::isVowel)
            } else {
                isVowel(index - 2) && isConsonant(index - 1) && isConsonant(index + 1) && isVowel(index + 2)
            }
            if (silent) {
                sounds[index] = BrahmicSound.SILENT_VOWEL
                latin[index] = ""
            }
        }
    }

    private fun String.capitalizeFirstLetter(): String =
        if (isEmpty()) this else replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString() }

    private val DIGRAPHS = mapOf(
        // Standard yōon
        "きゃ" to "kya", "きゅ" to "kyu", "きょ" to "kyo",
        "しゃ" to "sha", "しゅ" to "shu", "しょ" to "sho",
        "ちゃ" to "cha", "ちゅ" to "chu", "ちょ" to "cho",
        "にゃ" to "nya", "にゅ" to "nyu", "にょ" to "nyo",
        "ひゃ" to "hya", "ひゅ" to "hyu", "ひょ" to "hyo",
        "みゃ" to "mya", "みゅ" to "myu", "みょ" to "myo",
        "りゃ" to "rya", "りゅ" to "ryu", "りょ" to "ryo",
        "ぎゃ" to "gya", "ぎゅ" to "gyu", "ぎょ" to "gyo",
        "じゃ" to "ja", "じゅ" to "ju", "じょ" to "jo",
        "ぢゃ" to "ja", "ぢゅ" to "ju", "ぢょ" to "jo",
        "びゃ" to "bya", "びゅ" to "byu", "びょ" to "byo",
        "ぴゃ" to "pya", "ぴゅ" to "pyu", "ぴょ" to "pyo",
        // Extended foreign-word katakana (converted to hiragana range)
        "てぃ" to "ti", "でぃ" to "di", "てゅ" to "tyu", "でゅ" to "dyu",
        "とぅ" to "tu", "どぅ" to "du",
        "ふぁ" to "fa", "ふぃ" to "fi", "ふぇ" to "fe", "ふぉ" to "fo", "ふゅ" to "fyu",
        "うぃ" to "wi", "うぇ" to "we", "うぉ" to "wo",
        "ゔぁ" to "va", "ゔぃ" to "vi", "ゔぇ" to "ve", "ゔぉ" to "vo", "ゔゅ" to "vyu",
        "しぇ" to "she", "じぇ" to "je", "ちぇ" to "che",
        "つぁ" to "tsa", "つぃ" to "tsi", "つぇ" to "tse", "つぉ" to "tso",
        "くぁ" to "kwa", "くぃ" to "kwi", "くぇ" to "kwe", "くぉ" to "kwo",
        "ぐぁ" to "gwa"
    )

    private val SINGLE = mapOf(
        'あ' to "a", 'い' to "i", 'う' to "u", 'え' to "e", 'お' to "o",
        'ぁ' to "a", 'ぃ' to "i", 'ぅ' to "u", 'ぇ' to "e", 'ぉ' to "o",
        'か' to "ka", 'き' to "ki", 'く' to "ku", 'け' to "ke", 'こ' to "ko",
        'さ' to "sa", 'し' to "shi", 'す' to "su", 'せ' to "se", 'そ' to "so",
        'た' to "ta", 'ち' to "chi", 'つ' to "tsu", 'て' to "te", 'と' to "to",
        'な' to "na", 'に' to "ni", 'ぬ' to "nu", 'ね' to "ne", 'の' to "no",
        'は' to "ha", 'ひ' to "hi", 'ふ' to "fu", 'へ' to "he", 'ほ' to "ho",
        'ま' to "ma", 'み' to "mi", 'む' to "mu", 'め' to "me", 'も' to "mo",
        'や' to "ya", 'ゆ' to "yu", 'よ' to "yo",
        'ゃ' to "ya", 'ゅ' to "yu", 'ょ' to "yo",
        'ら' to "ra", 'り' to "ri", 'る' to "ru", 'れ' to "re", 'ろ' to "ro",
        'わ' to "wa", 'ゐ' to "i", 'ゑ' to "e", 'を' to "o", 'ん' to "n",
        'ゔ' to "vu",
        'が' to "ga", 'ぎ' to "gi", 'ぐ' to "gu", 'げ' to "ge", 'ご' to "go",
        'ざ' to "za", 'じ' to "ji", 'ず' to "zu", 'ぜ' to "ze", 'ぞ' to "zo",
        'だ' to "da", 'ぢ' to "ji", 'づ' to "zu", 'で' to "de", 'ど' to "do",
        'ば' to "ba", 'び' to "bi", 'ぶ' to "bu", 'べ' to "be", 'ぼ' to "bo",
        'ぱ' to "pa", 'ぴ' to "pi", 'ぷ' to "pu", 'ぺ' to "pe", 'ぽ' to "po",
        '・' to " ", '。' to ".", '、' to ",", '！' to "!", '？' to "?",
        '　' to " "
    )

    private val POLYPHONE_OVERRIDE = mapOf(
        '中' to "zhong", '行' to "xing", '长' to "chang", '重' to "zhong", '好' to "hao",
        '觉' to "jue", '得' to "de", '地' to "di", '的' to "de", '了' to "le",
        '还' to "hai", '只' to "zhi", '着' to "zhe", '没' to "mei", '为' to "wei",
        '难' to "nan", '空' to "kong", '间' to "jian", '数' to "shu", '差' to "cha",
        '调' to "diao", '传' to "chuan", '弹' to "tan", '发' to "fa", '分' to "fen",
        '过' to "guo", '和' to "he", '会' to "hui", '看' to "kan", '男' to "nan",
        '女' to "nü", '儿' to "er", '那' to "na", '哪' to "na", '啊' to "a",
        '吗' to "ma", '呢' to "ne", '吧' to "ba", '嗯' to "en", '哦' to "o",
        '喔' to "o", '哇' to "wa", '咦' to "yi", '呀' to "ya", '嘛' to "ma"
    )

    private val CONTEXT_PINYIN = mapOf(
        '音' to mapOf('乐' to "yue"),
        '快' to mapOf('乐' to "le"),
        '欢' to mapOf('乐' to "le"),
        '娱' to mapOf('乐' to "le"),
        '生' to mapOf('长' to "zhang"),
        '成' to mapOf('长' to "zhang"),
        '长' to mapOf('大' to "da"),
        '重' to mapOf('复' to "fu"),
        '再' to mapOf('重' to "chong"),
        '严' to mapOf('重' to "zhong"),
        '地' to mapOf('方' to "di"),
        '大' to mapOf('地' to "di"),
        '土' to mapOf('地' to "di")
    )

    private val HANGUL_CHO = mapOf(
        "ᄀ" to "g", "ᄁ" to "kk", "ᄂ" to "n", "ᄃ" to "d", "ᄄ" to "tt", "ᄅ" to "r",
        "ᄆ" to "m", "ᄇ" to "b", "ᄈ" to "pp", "ᄉ" to "s", "ᄊ" to "ss", "ᄋ" to "",
        "ᄌ" to "j", "ᄍ" to "jj", "ᄎ" to "ch", "ᄏ" to "k", "ᄐ" to "t", "ᄑ" to "p", "ᄒ" to "h"
    )

    private val HANGUL_JUNG = mapOf(
        "ᅡ" to "a", "ᅢ" to "ae", "ᅣ" to "ya", "ᅤ" to "yae", "ᅥ" to "eo", "ᅦ" to "e",
        "ᅧ" to "yeo", "ᅨ" to "ye", "ᅩ" to "o", "ᅪ" to "wa", "ᅫ" to "wae", "ᅬ" to "oe",
        "ᅭ" to "yo", "ᅮ" to "u", "ᅯ" to "wo", "ᅰ" to "we", "ᅱ" to "wi", "ᅲ" to "yu",
        "ᅳ" to "eu", "ᅴ" to "eui", "ᅵ" to "i"
    )

    private val HANGUL_JONG = mapOf(
        "ᆨ" to "k", "ᆨᄋ" to "g", "ᆨᄂ" to "ngn", "ᆨᄅ" to "ngn", "ᆨᄆ" to "ngm", "ᆨᄒ" to "kh",
        "ᆩ" to "kk", "ᆩᄋ" to "kg", "ᆩᄂ" to "ngn", "ᆩᄅ" to "ngn", "ᆩᄆ" to "ngm", "ᆩᄒ" to "kh",
        "ᆪ" to "k", "ᆪᄋ" to "ks", "ᆪᄂ" to "ngn", "ᆪᄅ" to "ngn", "ᆪᄆ" to "ngm", "ᆪᄒ" to "kch",
        "ᆫ" to "n", "ᆫᄅ" to "ll", "ᆬ" to "n", "ᆬᄋ" to "nj", "ᆬᄂ" to "nn", "ᆬᄅ" to "nn", "ᆬᄆ" to "nm", "ᆬᄒ" to "nch",
        "ᆭ" to "n", "ᆭᄋ" to "nh", "ᆭᄀ" to "nk", "ᆭᄃ" to "nt", "ᆭᄌ" to "nch", "ᆭᄅ" to "nn",
        "ᆮ" to "t", "ᆮᄋ" to "d", "ᆮᄂ" to "nn", "ᆮᄅ" to "nn", "ᆮᄆ" to "nm", "ᆮᄒ" to "th",
        "ᆯ" to "l", "ᆯᄋ" to "r", "ᆯᄂ" to "ll", "ᆯᄅ" to "ll",
        "ᆰ" to "k", "ᆰᄋ" to "lg", "ᆰᄂ" to "ngn", "ᆰᄅ" to "ngn", "ᆰᄆ" to "ngm", "ᆰᄒ" to "lkh",
        "ᆱ" to "m", "ᆱᄋ" to "lm", "ᆱᄂ" to "mn", "ᆱᄅ" to "mn", "ᆱᄆ" to "mm", "ᆱᄒ" to "lmh",
        "ᆲ" to "p", "ᆲᄋ" to "lb", "ᆲᄂ" to "mn", "ᆲᄅ" to "mn", "ᆲᄆ" to "mm", "ᆲᄒ" to "lph",
        "ᆳ" to "t", "ᆳᄋ" to "ls", "ᆳᄂ" to "nn", "ᆳᄅ" to "nn", "ᆳᄆ" to "nm", "ᆳᄒ" to "lsh",
        "ᆴ" to "t", "ᆴᄋ" to "lt", "ᆴᄂ" to "nn", "ᆴᄅ" to "nn", "ᆴᄆ" to "nm", "ᆴᄒ" to "lth",
        "ᆵ" to "p", "ᆵᄋ" to "lp", "ᆵᄂ" to "mn", "ᆵᄅ" to "mn", "ᆵᄆ" to "mm", "ᆵᄒ" to "lph",
        "ᆶ" to "l", "ᆶᄋ" to "lh", "ᆶᄀ" to "lk", "ᆶᄃ" to "lt", "ᆶᄌ" to "lch", "ᆶᄂ" to "ll", "ᆶᄅ" to "ll", "ᆶᄆ" to "lm", "ᆶᄒ" to "lh",
        "ᆷ" to "m", "ᆷᄅ" to "mn",
        "ᆸ" to "p", "ᆸᄋ" to "b", "ᆸᄂ" to "mn", "ᆸᄅ" to "mn", "ᆸᄆ" to "mm", "ᆸᄒ" to "ph",
        "ᆹ" to "p", "ᆹᄋ" to "ps", "ᆹᄂ" to "mn", "ᆹᄅ" to "mn", "ᆹᄆ" to "mm", "ᆹᄒ" to "psh",
        "ᆺ" to "t", "ᆺᄋ" to "s", "ᆺᄂ" to "nn", "ᆺᄅ" to "nn", "ᆺᄆ" to "nm", "ᆺᄒ" to "sh",
        "ᆻ" to "t", "ᆻᄋ" to "ss", "ᆻᄂ" to "nn", "ᆻᄅ" to "nn", "ᆻᄆ" to "nm", "ᆻᄒ" to "th",
        "ᆼ" to "ng",
        "ᆽ" to "t", "ᆽᄋ" to "j", "ᆽᄂ" to "nn", "ᆽᄅ" to "nn", "ᆽᄆ" to "nm", "ᆽᄒ" to "ch",
        "ᆾ" to "t", "ᆾᄋ" to "ch", "ᆾᄂ" to "nn", "ᆾᄅ" to "nn", "ᆾᄆ" to "nm", "ᆾᄒ" to "ch",
        "ᆿ" to "k", "ᆿᄋ" to "k", "ᆿᄂ" to "ngn", "ᆿᄅ" to "ngn", "ᆿᄆ" to "ngm", "ᆿᄒ" to "kh",
        "ᇀ" to "t", "ᇀᄋ" to "t", "ᇀᄂ" to "nn", "ᇀᄅ" to "nn", "ᇀᄆ" to "nm", "ᇀᄒ" to "th",
        "ᇁ" to "p", "ᇁᄋ" to "p", "ᇁᄂ" to "mn", "ᇁᄅ" to "mn", "ᇁᄆ" to "mm", "ᇁᄒ" to "ph",
        "ᇂ" to "t", "ᇂᄋ" to "h", "ᇂᄂ" to "nn", "ᇂᄅ" to "nn", "ᇂᄆ" to "mm", "ᇂᄒ" to "t", "ᇂᄀ" to "k", "ᇂᄃ" to "t", "ᇂᄌ" to "ch"
    )

    private val DEVANAGARI_ROMAJI_MAP = mapOf(
        "अ" to "a", "आ" to "aa", "इ" to "i", "ई" to "ee", "उ" to "u", "ऊ" to "oo", "ऋ" to "ri", "ए" to "e", "ऐ" to "ai", "ओ" to "o", "औ" to "au", "ऍ" to "e", "ऑ" to "o",
        "क" to "k", "ख" to "kh", "ग" to "g", "घ" to "gh", "ङ" to "ng", "च" to "ch", "छ" to "chh", "ज" to "j", "झ" to "jh", "ञ" to "ny",
        "ट" to "t", "ठ" to "th", "ड" to "d", "ढ" to "dh", "ण" to "n", "त" to "t", "थ" to "th", "द" to "d", "ध" to "dh", "न" to "n",
        "प" to "p", "फ" to "ph", "ब" to "b", "भ" to "bh", "म" to "m", "य" to "y", "र" to "r", "ल" to "l", "ळ" to "l", "व" to "v",
        "श" to "sh", "ष" to "sh", "स" to "s", "ह" to "h", "ज्ञ" to "gy",
        "ा" to "aa", "ि" to "i", "ी" to "ee", "ु" to "u", "ू" to "oo", "ृ" to "ri", "े" to "e", "ै" to "ai", "ो" to "o", "ौ" to "au", "ॅ" to "e", "ॉ" to "o",
        "ं" to "n", "ः" to "h", "ँ" to "n", "़" to "", "्" to "", "ॐ" to "Om", "ऽ" to "", "।" to ".", "॥" to ".",
        "क\u093C" to "q", "ख\u093C" to "kh", "ग\u093C" to "g", "ज\u093C" to "z", "ड\u093C" to "r", "ढ\u093C" to "rh", "फ\u093C" to "f", "य\u093C" to "y"
    )

    private val GURMUKHI_ROMAJI_MAP = mapOf(
        "ੳ" to "o", "ਅ" to "a", "ੲ" to "e", "ਆ" to "aa", "ਇ" to "i", "ਈ" to "ee", "ਉ" to "u", "ਊ" to "oo", "ਏ" to "e", "ਐ" to "ai", "ਓ" to "o", "ਔ" to "au",
        "ਸ" to "s", "ਹ" to "h", "ਕ" to "k", "ਖ" to "kh", "ਗ" to "g", "ਘ" to "gh", "ਙ" to "ng", "ਚ" to "ch", "ਛ" to "chh", "ਜ" to "j", "ਝ" to "jh", "ਞ" to "ny",
        "ਟ" to "t", "ਠ" to "th", "ਡ" to "d", "ਢ" to "dh", "ਣ" to "n", "ਤ" to "t", "ਥ" to "th", "ਦ" to "d", "ਧ" to "dh", "ਨ" to "n",
        "ਪ" to "p", "ਫ" to "ph", "ਬ" to "b", "ਭ" to "bh", "ਮ" to "m", "ਯ" to "y", "ਰ" to "r", "ਲ" to "l", "ਵ" to "v", "ੜ" to "r",
        "ਸ਼" to "sh", "ਖ਼" to "kh", "ਗ਼" to "g", "ਜ਼" to "z", "ਫ਼" to "f", "ਲ਼" to "l",
        "ਾ" to "aa", "ਿ" to "i", "ੀ" to "ee", "ੁ" to "u", "ੂ" to "oo", "ੇ" to "e", "ੈ" to "ai", "ੋ" to "o", "ੌ" to "au",
        "ੰ" to "n", "ਂ" to "n", "ੱ" to "", "੍" to "", "਼" to "", "ੴ" to "Ek Onkar"
    )
}
