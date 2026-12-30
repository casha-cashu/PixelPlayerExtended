package com.pixel.player.desktop.lyrics

import androidx.compose.runtime.Immutable

@Immutable
data class LyricWord(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val startsNewWord: Boolean = true
)

@Immutable
data class LyricLine(
    val timeMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricWord> = emptyList(),
    val backgroundText: String? = null,
    val backgroundWords: List<LyricWord> = emptyList(),
    val translation: String? = null,
    val backgroundTranslation: String? = null,
    val voice: String? = null
) {
    val hasRealWordTimings: Boolean
        get() = words.isNotEmpty() && (
            (words.size >= 2 && words.zipWithNext().any { (a, b) -> b.startMs > a.startMs }) ||
                (words.size == 1 && words[0].endMs > words[0].startMs + 80L)
            )

    val hasRealBackgroundWordTimings: Boolean
        get() = backgroundWords.isNotEmpty() && (
            (backgroundWords.size >= 2 && backgroundWords.zipWithNext().any { (a, b) -> b.startMs > a.startMs }) ||
                (backgroundWords.size == 1 && backgroundWords[0].endMs > backgroundWords[0].startMs + 80L)
            )
}

@Immutable
data class ParsedLyrics(
    val rawContent: String,
    val syncedLines: List<LyricLine> = emptyList(),
    val plainLines: List<String> = emptyList(),
    val provider: String? = null,
    val syncOffsetMs: Int = 0
) {
    val isSynced: Boolean
        get() = syncedLines.isNotEmpty()

    val isWordSynced: Boolean
        get() = syncedLines.any { it.hasRealWordTimings }

    val hasTranslation: Boolean
        get() = syncedLines.any { !it.translation.isNullOrBlank() || !it.backgroundTranslation.isNullOrBlank() } ||
            plainLines.any { '\n' in it }
}

@Immutable
data class LyricsSearchCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSec: Int,
    val rawContent: String,
    val providerName: String,
    val providerId: String,
    val isWordSynced: Boolean,
    val isSynced: Boolean
)

@Immutable
data class LyricWordCluster(
    val words: List<LyricWord>,
    val hasLeadingSpace: Boolean
) {
    val text: String = words.joinToString("") { it.text }
}
