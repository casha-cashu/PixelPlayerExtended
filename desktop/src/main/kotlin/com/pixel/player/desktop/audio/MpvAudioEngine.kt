package com.pixel.player.desktop.audio

import com.pixel.player.desktop.data.EqualizerState
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.DoubleByReference
import com.sun.jna.ptr.IntByReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.Closeable
import java.util.Locale

data class PlaybackSnapshot(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val isLoaded: Boolean = false,
    val isPaused: Boolean = true,
    val eofReached: Boolean = false,
    val speed: Float = 1f,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
    val currentFilePath: String? = null
)

interface LibC : Library {
    fun setlocale(category: Int, locale: String): String?

    companion object {
        // glibc LC_NUMERIC == 1
        const val LC_NUMERIC = 1
        val INSTANCE: LibC? = runCatching { Native.load("c", LibC::class.java) }.getOrNull()
    }
}

interface LibMpv : Library {
    fun mpv_create(): Pointer?
    fun mpv_initialize(ctx: Pointer): Int
    fun mpv_set_option_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_command(ctx: Pointer, args: Array<String?>): Int
    fun mpv_set_property_string(ctx: Pointer, name: String, data: String): Int
    fun mpv_get_property(ctx: Pointer, name: String, format: Int, data: Pointer): Int
    fun mpv_get_property_string(ctx: Pointer, name: String): Pointer?
    fun mpv_free(data: Pointer?)
    fun mpv_terminate_destroy(ctx: Pointer)

    companion object {
        const val MPV_FORMAT_FLAG = 3
        const val MPV_FORMAT_DOUBLE = 5

        fun tryLoad(): LibMpv? = runCatching {
            Native.load("mpv", LibMpv::class.java)
        }.getOrNull()
    }
}

/**
 * Native Linux audio engine backed by `libmpv.so.2` over PipeWire/ALSA.
 *
 * Calls `libc.setlocale(LC_NUMERIC, "C")` prior to `mpv_create()`, which is mandatory on
 * non-C locales (e.g., `ru_RU.UTF-8`) where `mpv_create()` otherwise returns `NULL`.
 */
class MpvAudioEngine(
    private val onTrackEnded: () -> Unit = {}
) : Closeable {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private val libMpv: LibMpv?
    private var handle: Pointer? = null
    private var pollJob: Job? = null

    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    val isAvailable: Boolean
        get() = handle != null

    @Volatile
    private var lastEndTriggerToken: Long = -1L

    @Volatile
    private var loadGeneration: Long = 0L

    @Volatile
    private var pendingSeekMs: Long? = null

    @Volatile
    private var hasSeenPlayingForGeneration: Long = -1L

    @Volatile
    private var currentFilePath: String? = null

    init {
        Locale.setDefault(Locale.US)
        LibC.INSTANCE?.runCatching { setlocale(LibC.LC_NUMERIC, "C") }
        libMpv = LibMpv.tryLoad()
        val mpv = libMpv
        if (mpv != null) {
            val ctx = runCatching { mpv.mpv_create() }.getOrNull()
            if (ctx != null) {
                mpv.mpv_set_option_string(ctx, "video", "no")
                mpv.mpv_set_option_string(ctx, "audio-display", "no")
                mpv.mpv_set_option_string(ctx, "terminal", "no")
                mpv.mpv_set_option_string(ctx, "idle", "yes")
                mpv.mpv_set_option_string(ctx, "gapless-audio", "yes")
                mpv.mpv_set_option_string(ctx, "ytdl", "no")
                mpv.mpv_set_option_string(ctx, "keep-open", "yes")
                mpv.mpv_set_option_string(ctx, "volume-max", "150")
                mpv.mpv_set_option_string(ctx, "volume", "85")
                val initCode = mpv.mpv_initialize(ctx)
                if (initCode >= 0) {
                    handle = ctx
                    startPolling()
                } else {
                    mpv.mpv_terminate_destroy(ctx)
                }
            }
        }
    }

    fun playFile(filePath: String, startPositionMs: Long = 0L, autoPlay: Boolean = true) {
        synchronized(lock) {
            val ctx = handle ?: return
            val mpv = libMpv ?: return
            loadGeneration += 1L
            currentFilePath = filePath
            pendingSeekMs = startPositionMs.takeIf { it > 0L }
            mpv.mpv_set_property_string(ctx, "pause", if (autoPlay) "no" else "yes")
            val args: Array<String?> = arrayOf("loadfile", filePath, "replace", null)
            mpv.mpv_command(ctx, args)
            _snapshot.value = _snapshot.value.copy(
                currentFilePath = filePath,
                positionMs = startPositionMs,
                isPaused = !autoPlay,
                isPlaying = autoPlay,
                isLoaded = true,
                eofReached = false
            )
        }
    }

    fun setPaused(paused: Boolean) {
        synchronized(lock) {
            val ctx = handle ?: return
            libMpv?.mpv_set_property_string(ctx, "pause", if (paused) "yes" else "no")
            _snapshot.value = _snapshot.value.copy(
                isPaused = paused,
                isPlaying = !paused && _snapshot.value.isLoaded
            )
        }
    }

    fun stop() {
        synchronized(lock) {
            val ctx = handle ?: return
            loadGeneration += 1L
            currentFilePath = null
            pendingSeekMs = null
            val args: Array<String?> = arrayOf("stop", null)
            libMpv?.mpv_command(ctx, args)
            _snapshot.value = _snapshot.value.copy(
                positionMs = 0L,
                durationMs = 0L,
                isPlaying = false,
                isPaused = true,
                isLoaded = false,
                eofReached = false,
                currentFilePath = null
            )
        }
    }

    fun seekTo(positionMs: Long) {
        synchronized(lock) {
            val ctx = handle ?: return
            val sec = String.format(Locale.ROOT, "%.3f", (positionMs.coerceAtLeast(0L)) / 1000.0)
            val args: Array<String?> = arrayOf("seek", sec, "absolute", "exact", null)
            libMpv?.mpv_command(ctx, args)
            _snapshot.value = _snapshot.value.copy(
                positionMs = positionMs.coerceAtLeast(0L),
                eofReached = false
            )
        }
    }

    fun setVolume(volume: Float) {
        synchronized(lock) {
            val clamped = volume.coerceIn(0f, 1f)
            val ctx = handle ?: return
            libMpv?.mpv_set_property_string(
                ctx,
                "volume",
                String.format(Locale.ROOT, "%.1f", clamped * 100f)
            )
            _snapshot.value = _snapshot.value.copy(volume = clamped)
        }
    }

    fun setMuted(muted: Boolean) {
        synchronized(lock) {
            val ctx = handle ?: return
            libMpv?.mpv_set_property_string(ctx, "mute", if (muted) "yes" else "no")
            _snapshot.value = _snapshot.value.copy(muted = muted)
        }
    }

    fun setSpeed(speed: Float) {
        synchronized(lock) {
            val clamped = speed.coerceIn(0.5f, 2.0f)
            val ctx = handle ?: return
            libMpv?.mpv_set_property_string(
                ctx,
                "speed",
                String.format(Locale.ROOT, "%.2f", clamped)
            )
            _snapshot.value = _snapshot.value.copy(speed = clamped)
        }
    }

    fun setEqualizer(state: EqualizerState) {
        synchronized(lock) {
            val ctx = handle ?: return
            if (!state.enabled) {
                libMpv?.mpv_set_property_string(ctx, "af", "")
                return
            }
            val filters = buildList {
                if (kotlin.math.abs(state.preampDb) > 0.05f) {
                    add(String.format(Locale.ROOT, "volume=volume=%.1fdB", state.preampDb))
                }
                EqualizerState.FREQUENCIES_HZ.forEachIndexed { idx, freq ->
                    val gain = state.bandsDb.getOrElse(idx) { 0f }.coerceIn(-12f, 12f)
                    if (kotlin.math.abs(gain) > 0.05f) {
                        add(String.format(Locale.ROOT, "equalizer=f=%d:t=o:w=1:g=%.1f", freq, gain))
                    }
                }
            }
            val af = if (filters.isEmpty()) "" else "lavfi=[${filters.joinToString(",")}]"
            libMpv?.mpv_set_property_string(ctx, "af", af)
        }
    }

    private fun startPolling() {
        pollJob = scope.launch {
            while (isActive) {
                val snap = readSnapshot()
                if (snap != null && snap != _snapshot.value) {
                    _snapshot.value = snap
                }
                val delayMs = if (snap?.isPlaying == true) 40L else 300L
                delay(delayMs)
            }
        }
    }

    private fun readSnapshot(): PlaybackSnapshot? {
        val triggerEnd: Boolean
        val result: PlaybackSnapshot
        val genSnapshot: Long
        synchronized(lock) {
            val ctx = handle ?: return null
            val mpv = libMpv ?: return null
            genSnapshot = loadGeneration

            val timePosSec = getDouble(mpv, ctx, "time-pos") ?: 0.0
            val durationSec = getDouble(mpv, ctx, "duration") ?: 0.0
            val paused = getFlag(mpv, ctx, "pause") ?: true
            val eof = getFlag(mpv, ctx, "eof-reached") ?: false
            val idle = getFlag(mpv, ctx, "core-idle") ?: true
            val vol = ((getDouble(mpv, ctx, "volume") ?: 85.0) / 100.0).toFloat().coerceIn(0f, 1f)
            val muted = getFlag(mpv, ctx, "mute") ?: false
            val speed = (getDouble(mpv, ctx, "speed") ?: 1.0).toFloat()

            val posMs = (timePosSec * 1000.0).toLong().coerceAtLeast(0L)
            val durMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L)
            val isLoaded = currentFilePath != null && !idle || (currentFilePath != null && durMs > 0L)
            val isPlaying = currentFilePath != null && !paused && !eof

            if (isPlaying && durMs > 0L) {
                hasSeenPlayingForGeneration = genSnapshot
            }

            // Apply initial seek once mpv reports duration > 0
            val seekTarget = pendingSeekMs
            if (seekTarget != null && durMs > 0L) {
                pendingSeekMs = null
                val sec = String.format(Locale.ROOT, "%.3f", seekTarget / 1000.0)
                val args: Array<String?> = arrayOf("seek", sec, "absolute", "exact", null)
                mpv.mpv_command(ctx, args)
            }

            triggerEnd = eof &&
                hasSeenPlayingForGeneration == genSnapshot &&
                lastEndTriggerToken != genSnapshot &&
                durMs > 0L

            if (triggerEnd) {
                lastEndTriggerToken = genSnapshot
            }

            result = PlaybackSnapshot(
                positionMs = posMs,
                durationMs = durMs,
                isPlaying = isPlaying,
                isLoaded = isLoaded,
                isPaused = paused,
                eofReached = eof,
                speed = speed,
                volume = vol,
                muted = muted,
                currentFilePath = currentFilePath
            )
        }
        if (triggerEnd) {
            onTrackEnded()
        }
        return result
    }

    private fun getDouble(mpv: LibMpv, ctx: Pointer, name: String): Double? {
        val ref = DoubleByReference()
        val rc = mpv.mpv_get_property(ctx, name, LibMpv.MPV_FORMAT_DOUBLE, ref.pointer)
        return if (rc >= 0) ref.value.takeIf { it.isFinite() } else null
    }

    private fun getFlag(mpv: LibMpv, ctx: Pointer, name: String): Boolean? {
        val ref = IntByReference()
        val rc = mpv.mpv_get_property(ctx, name, LibMpv.MPV_FORMAT_FLAG, ref.pointer)
        return if (rc >= 0) ref.value != 0 else null
    }

    override fun close() {
        pollJob?.cancel()
        scope.cancel()
        synchronized(lock) {
            val ctx = handle
            handle = null
            if (ctx != null) {
                runCatching { libMpv?.mpv_terminate_destroy(ctx) }
            }
        }
    }
}
