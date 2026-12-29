package com.pixel.player.data.network.lyrics

import androidx.annotation.Keep
import com.google.gson.annotations.SerializedName

/**
 * Represents the response from the LRCLIB API or an external lyrics provider.
 * Contains the song's lyrics in both plain and synced formats.
 */
@Keep
data class LrcLibResponse(
    @SerializedName("id") val id: Int,
    @SerializedName("name") val name: String,
    @SerializedName("artistName") val artistName: String,
    @SerializedName("albumName") val albumName: String,
    @SerializedName("duration") val duration: Double,
    @SerializedName("plainLyrics") val plainLyrics: String?,
    @SerializedName("syncedLyrics") val syncedLyrics: String?,
    @SerializedName("lyricsfile") val lyricsfile: String? = null,
    @SerializedName("hasWordSync") val hasWordSync: Boolean? = null,
    @Transient val providerName: String? = null,
) {
    // Gson creates the object without running initializers, so this cannot be a lazy delegate.
    @Transient
    private var convertedLyricsfile: String? = null

    @Transient
    @Volatile
    private var cachedHasWordSynced: Boolean? = null

    /** [lyricsfile] as enhanced LRC, empty when it has no timed lines: untimed records have one too. */
    private val timedLyricsfile: String
        get() = convertedLyricsfile
            ?: LyricsfileParser.toEnhancedLrc(lyricsfile).orEmpty().also { convertedLyricsfile = it }

    val hasWordSyncedContent: Boolean
        get() {
            cachedHasWordSynced?.let { return it }
            val computed = when {
                !lyricsfile.isNullOrBlank() && hasWordSync == true -> true
                !syncedLyrics.isNullOrBlank() && hasEnhancedWordTiming(syncedLyrics) -> true
                !lyricsfile.isNullOrBlank() && hasWordSync == null ->
                    timedLyricsfile.takeIf { it.isNotEmpty() }?.let(::hasEnhancedWordTiming) == true
                else -> false
            }
            cachedHasWordSynced = computed
            return computed
        }

    val hasSyncedContent: Boolean
        get() = !syncedLyrics.isNullOrBlank() || hasWordSync == true || timedLyricsfile.isNotEmpty()

    internal fun rawContentFingerprint(): Int =
        lyricsfile?.hashCode() ?: syncedLyrics?.hashCode() ?: plainLyrics?.hashCode() ?: 0

    internal fun preferredLyricsContent(): String? =
        timedLyricsfile.takeIf { it.isNotEmpty() && hasWordSync != false }
            ?: syncedLyrics?.takeIf { it.isNotBlank() }
            ?: plainLyrics?.takeIf { it.isNotBlank() }

    companion object {
        private val WORD_TIMING_START_TAG_REGEX = Regex("""<(\d{1,3}:\d{2}(?:[.:]\d{1,3})?)>[^<\r\n]*?\S""")

        internal fun hasEnhancedWordTiming(lrcText: String): Boolean {
            return lrcText.lineSequence().any { rawLine ->
                val matches = WORD_TIMING_START_TAG_REGEX.findAll(rawLine).iterator()
                if (!matches.hasNext()) return@any false
                val firstTs = matches.next().groupValues[1]
                while (matches.hasNext()) {
                    if (matches.next().groupValues[1] != firstTs) return@any true
                }
                false
            }
        }
    }
}
