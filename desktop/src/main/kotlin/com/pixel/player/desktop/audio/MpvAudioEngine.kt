package com.pixel.player.desktop.audio

import com.pixel.player.desktop.data.EqualizerState
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.ptr.DoubleByReference
import com.sun.jna.ptr.IntByReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.Closeable
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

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
 * All JNA calls execute strictly on a dedicated single-thread actor ([mpvExecutor]) so
 * the Compose/Swing UI thread NEVER blocks on locks or native IPC.
 *
 * Calls `libc.setlocale(LC_NUMERIC, "C")` prior to `mpv_create()`, which is mandatory on
 * non-C locales (e.g., `ru_RU.UTF-8`) where `mpv_create()` otherwise returns `NULL`.
 */
class MpvAudioEngine(
    private val onTrackEnded: () -> Unit = {}
) : Closeable {

    private val mpvExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "mpv-actor").apply { isDaemon = true }
    }
    private val mpvDispatcher = mpvExecutor.asCoroutineDispatcher()
    private val scope = CoroutineScope(SupervisorJob() + mpvDispatcher)

    private var libMpv: LibMpv? = null
    private var handle: Pointer? = null
    private var pollJob: Job? = null

    @Volatile
    private var closed = false

    @Volatile
    private var availableFlag = false

    private val _snapshot = MutableStateFlow(PlaybackSnapshot())
    val snapshot: StateFlow<PlaybackSnapshot> = _snapshot.asStateFlow()

    val isAvailable: Boolean
        get() = availableFlag

    private var lastEndTriggerToken: Long = -1L
    private var loadGeneration: Long = 0L
    private var pendingSeekMs: Long? = null
    private var hasSeenPlayingForGeneration: Long = -1L
    private var currentFilePath: String? = null

    // Coalesced high-frequency slider updates so dragging volume/EQ never floods libmpv.
    private val pendingVolume = AtomicReference<Float?>(null)
    private val volumeDrainScheduled = AtomicBoolean(false)
    private val pendingEq = AtomicReference<EqualizerState?>(null)
    private val eqDrainScheduled = AtomicBoolean(false)

    init {
        Locale.setDefault(Locale.US)
        LibC.INSTANCE?.runCatching { setlocale(LibC.LC_NUMERIC, "C") }
        val loaded = LibMpv.tryLoad()
        libMpv = loaded
        if (loaded != null) {
            val ctx = runCatching { loaded.mpv_create() }.getOrNull()
            if (ctx != null) {
                loaded.mpv_set_option_string(ctx, "video", "no")
                loaded.mpv_set_option_string(ctx, "audio-display", "no")
                loaded.mpv_set_option_string(ctx, "terminal", "no")
                loaded.mpv_set_option_string(ctx, "idle", "yes")
                loaded.mpv_set_option_string(ctx, "gapless-audio", "yes")
                loaded.mpv_set_option_string(ctx, "ytdl", "no")
                loaded.mpv_set_option_string(ctx, "keep-open", "yes")
                loaded.mpv_set_option_string(ctx, "volume-max", "150")
                loaded.mpv_set_option_string(ctx, "volume", "85")
                val initCode = loaded.mpv_initialize(ctx)
                if (initCode >= 0) {
                    handle = ctx
                    availableFlag = true
                    startPolling()
                } else {
                    loaded.mpv_terminate_destroy(ctx)
                }
            }
        }
    }

    private fun dispatch(block: (LibMpv, Pointer) -> Unit) {
        if (closed || !availableFlag) return
        runCatching {
            mpvExecutor.execute {
                val ctx = handle ?: return@execute
                val mpv = libMpv ?: return@execute
                if (closed) return@execute
                runCatching { block(mpv, ctx) }
            }
        }
    }

    fun playFile(filePath: String, startPositionMs: Long = 0L, autoPlay: Boolean = true) {
        val safeStart = startPositionMs.coerceAtLeast(0L)
        _snapshot.update {
            it.copy(
                currentFilePath = filePath,
                positionMs = safeStart,
                isPaused = !autoPlay,
                isPlaying = autoPlay,
                isLoaded = true,
                eofReached = false
            )
        }
        dispatch { mpv, ctx ->
            loadGeneration += 1L
            currentFilePath = filePath
            pendingSeekMs = safeStart.takeIf { it > 0L }
            mpv.mpv_set_property_string(ctx, "pause", if (autoPlay) "no" else "yes")
            val args: Array<String?> = arrayOf("loadfile", filePath, "replace", null)
            mpv.mpv_command(ctx, args)
        }
    }

    fun setPaused(paused: Boolean) {
        _snapshot.update {
            it.copy(
                isPaused = paused,
                isPlaying = !paused && it.isLoaded
            )
        }
        dispatch { mpv, ctx ->
            mpv.mpv_set_property_string(ctx, "pause", if (paused) "yes" else "no")
        }
    }

    fun stop() {
        _snapshot.update {
            it.copy(
                positionMs = 0L,
                durationMs = 0L,
                isPlaying = false,
                isPaused = true,
                isLoaded = false,
                eofReached = false,
                currentFilePath = null
            )
        }
        dispatch { mpv, ctx ->
            loadGeneration += 1L
            currentFilePath = null
            pendingSeekMs = null
            val args: Array<String?> = arrayOf("stop", null)
            mpv.mpv_command(ctx, args)
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        _snapshot.update { it.copy(positionMs = clamped, eofReached = false) }
        dispatch { mpv, ctx ->
            val sec = String.format(Locale.ROOT, "%.3f", clamped / 1000.0)
            val args: Array<String?> = arrayOf("seek", sec, "absolute", "exact", null)
            mpv.mpv_command(ctx, args)
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _snapshot.update { it.copy(volume = clamped) }
        pendingVolume.set(clamped)
        if (volumeDrainScheduled.compareAndSet(false, true)) {
            dispatch { mpv, ctx ->
                volumeDrainScheduled.set(false)
                val target = pendingVolume.getAndSet(null) ?: return@dispatch
                mpv.mpv_set_property_string(
                    ctx,
                    "volume",
                    String.format(Locale.ROOT, "%.1f", target * 100f)
                )
            }
        }
    }

    fun setMuted(muted: Boolean) {
        _snapshot.update { it.copy(muted = muted) }
        dispatch { mpv, ctx ->
            mpv.mpv_set_property_string(ctx, "mute", if (muted) "yes" else "no")
        }
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _snapshot.update { it.copy(speed = clamped) }
        dispatch { mpv, ctx ->
            mpv.mpv_set_property_string(
                ctx,
                "speed",
                String.format(Locale.ROOT, "%.2f", clamped)
            )
        }
    }

    fun setEqualizer(state: EqualizerState) {
        pendingEq.set(state)
        if (eqDrainScheduled.compareAndSet(false, true)) {
            dispatch { mpv, ctx ->
                eqDrainScheduled.set(false)
                val eq = pendingEq.getAndSet(null) ?: return@dispatch
                applyEqualizerLocked(mpv, ctx, eq)
            }
        }
    }

    private fun applyEqualizerLocked(mpv: LibMpv, ctx: Pointer, state: EqualizerState) {
        if (!state.enabled) {
            mpv.mpv_set_property_string(ctx, "af", "")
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
        mpv.mpv_set_property_string(ctx, "af", af)
    }

    private fun startPolling() {
        pollJob = scope.launch {
            while (isActive && !closed) {
                val (snap, ended) = readSnapshotOnActor()
                if (snap != null && snap != _snapshot.value) {
                    _snapshot.value = snap
                }
                if (ended) {
                    onTrackEnded()
                }
                val delayMs = if (snap?.isPlaying == true) 100L else 300L
                delay(delayMs)
            }
        }
    }

    private fun readSnapshotOnActor(): Pair<PlaybackSnapshot?, Boolean> {
        val ctx = handle ?: return null to false
        val mpv = libMpv ?: return null to false
        val genSnapshot = loadGeneration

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
        val isLoaded = (currentFilePath != null && !idle) || (currentFilePath != null && durMs > 0L)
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

        val triggerEnd = eof &&
            hasSeenPlayingForGeneration == genSnapshot &&
            lastEndTriggerToken != genSnapshot &&
            durMs > 0L

        if (triggerEnd) {
            lastEndTriggerToken = genSnapshot
        }

        val result = PlaybackSnapshot(
            positionMs = posMs,
            durationMs = durMs,
            isPlaying = isPlaying,
            isLoaded = isLoaded,
            isPaused = paused,
            eofReached = eof,
            speed = speed,
            volume = pendingVolume.get() ?: vol,
            muted = muted,
            currentFilePath = currentFilePath
        )
        return result to triggerEnd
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
        if (closed) return
        closed = true
        availableFlag = false
        pollJob?.cancel()
        scope.cancel()
        runCatching {
            mpvExecutor.submit {
                val ctx = handle
                handle = null
                if (ctx != null) {
                    runCatching { libMpv?.mpv_terminate_destroy(ctx) }
                }
            }.get(500, TimeUnit.MILLISECONDS)
        }
        mpvExecutor.shutdownNow()
    }
}
