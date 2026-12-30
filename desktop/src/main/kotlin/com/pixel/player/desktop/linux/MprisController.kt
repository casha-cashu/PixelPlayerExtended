package com.pixel.player.desktop.linux

import com.pixel.player.desktop.data.DesktopTrack
import com.pixel.player.desktop.data.RepeatMode
import org.freedesktop.dbus.DBusPath
import org.freedesktop.dbus.annotations.DBusInterfaceName
import org.freedesktop.dbus.connections.impl.DBusConnection
import org.freedesktop.dbus.connections.impl.DBusConnectionBuilder
import org.freedesktop.dbus.interfaces.DBusInterface
import org.freedesktop.dbus.interfaces.Properties
import org.freedesktop.dbus.types.Variant
import java.io.Closeable
import java.io.File

@DBusInterfaceName("org.mpris.MediaPlayer2")
interface MprisRoot : DBusInterface {
    fun Raise()
    fun Quit()
}

@DBusInterfaceName("org.mpris.MediaPlayer2.Player")
interface MprisPlayer : DBusInterface {
    fun Next()
    fun Previous()
    fun Pause()
    fun PlayPause()
    fun Stop()
    fun Play()
    fun Seek(offsetUs: Long)
    fun SetPosition(trackId: DBusPath, positionUs: Long)
    fun OpenUri(uri: String)
}

interface MprisCallbacks {
    fun onPlay()
    fun onPause()
    fun onPlayPause()
    fun onStop()
    fun onNext()
    fun onPrevious()
    fun onSeekByUs(offsetUs: Long)
    fun onSeekToUs(positionUs: Long)
    fun onRaise()
    fun onQuit()
    fun onSetShuffle(enabled: Boolean)
    fun onSetLoopStatus(status: String)
    fun onSetVolume(volume: Double)
    fun currentPositionUs(): Long
}

/**
 * Exports `org.mpris.MediaPlayer2.PixelPlayerExtended` on the Linux session D-Bus
 * so `playerctl`, Hyprland media keys, and Waybar work seamlessly.
 */
class MprisController(
    private val callbacks: MprisCallbacks
) : Closeable {

    private var connection: DBusConnection? = null
    private var mprisObject: MprisObject? = null

    private var currentTrack: DesktopTrack? = null
    private var isPlaying: Boolean = false
    private var shuffleEnabled: Boolean = false
    private var repeatMode: RepeatMode = RepeatMode.OFF
    private var volume: Double = 0.85

    @Volatile
    var isRegistered: Boolean = false
        private set

    fun start(): Boolean = runCatching {
        val conn = DBusConnectionBuilder.forSessionBus().build()
        val obj = MprisObject()
        conn.exportObject(OBJECT_PATH, obj)
        conn.requestBusName(BUS_NAME)
        connection = conn
        mprisObject = obj
        isRegistered = true
        true
    }.onFailure { err ->
        System.err.println("[MPRIS] Failed to register: ${err::class.java.simpleName}: ${err.message}")
    }.getOrDefault(false)

    fun updateState(
        track: DesktopTrack?,
        playing: Boolean,
        shuffle: Boolean,
        repeat: RepeatMode,
        vol: Float
    ) {
        val trackChanged = currentTrack?.id != track?.id
        val statusChanged = isPlaying != playing
        val shuffleChanged = shuffleEnabled != shuffle
        val repeatChanged = repeatMode != repeat
        val volumeChanged = kotlin.math.abs(volume - vol.toDouble()) > 0.005

        currentTrack = track
        isPlaying = playing
        shuffleEnabled = shuffle
        repeatMode = repeat
        volume = vol.toDouble().coerceIn(0.0, 1.0)

        val conn = connection ?: return
        val changed = linkedMapOf<String, Variant<*>>()
        if (trackChanged) changed["Metadata"] = Variant(buildMetadata(track))
        if (statusChanged || trackChanged) changed["PlaybackStatus"] = Variant(playbackStatus())
        if (shuffleChanged) changed["Shuffle"] = Variant(shuffleEnabled)
        if (repeatChanged) changed["LoopStatus"] = Variant(loopStatus())
        if (volumeChanged) changed["Volume"] = Variant(volume)

        if (changed.isNotEmpty()) {
            runCatching {
                conn.sendMessage(
                    Properties.PropertiesChanged(
                        OBJECT_PATH,
                        PLAYER_IFACE,
                        changed,
                        emptyList()
                    )
                )
            }
        }
    }

    private fun playbackStatus(): String = when {
        currentTrack == null -> "Stopped"
        isPlaying -> "Playing"
        else -> "Paused"
    }

    private fun loopStatus(): String = when (repeatMode) {
        RepeatMode.OFF -> "None"
        RepeatMode.ALL -> "Playlist"
        RepeatMode.ONE -> "Track"
    }

    private fun buildMetadata(track: DesktopTrack?): Map<String, Variant<*>> {
        if (track == null) return emptyMap()
        val safeId = track.id.replace(Regex("[^a-zA-Z0-9_]"), "_").ifBlank { "track" }
        val map = linkedMapOf<String, Variant<*>>(
            "mpris:trackid" to Variant(DBusPath("/com/pixel/player/track/$safeId")),
            "mpris:length" to Variant(track.durationMs * 1000L),
            "xesam:title" to Variant(track.title),
            "xesam:artist" to Variant(listOf(track.artist)),
            "xesam:album" to Variant(track.album)
        )
        track.artPath?.let { path ->
            val file = File(path)
            if (file.isFile) {
                map["mpris:artUrl"] = Variant(file.toURI().toString())
            }
        }
        return map
    }

    private inner class MprisObject : MprisRoot, MprisPlayer, Properties {
        override fun getObjectPath(): String = OBJECT_PATH
        override fun isRemote(): Boolean = false

        override fun Raise() = callbacks.onRaise()
        override fun Quit() = callbacks.onQuit()

        override fun Next() = callbacks.onNext()
        override fun Previous() = callbacks.onPrevious()
        override fun Pause() = callbacks.onPause()
        override fun PlayPause() = callbacks.onPlayPause()
        override fun Stop() = callbacks.onStop()
        override fun Play() = callbacks.onPlay()
        override fun Seek(offsetUs: Long) = callbacks.onSeekByUs(offsetUs)
        override fun SetPosition(trackId: DBusPath, positionUs: Long) = callbacks.onSeekToUs(positionUs)
        override fun OpenUri(uri: String) = Unit

        @Suppress("UNCHECKED_CAST")
        override fun <A : Any?> Get(interfaceName: String?, propertyName: String?): A {
            val all = GetAll(interfaceName)
            val v = all[propertyName]
            return (v?.value ?: "") as A
        }

        override fun <A : Any?> Set(interfaceName: String?, propertyName: String?, value: A) {
            if (interfaceName != PLAYER_IFACE) return
            when (propertyName) {
                "Shuffle" -> (value as? Boolean)?.let(callbacks::onSetShuffle)
                "LoopStatus" -> (value as? String)?.let(callbacks::onSetLoopStatus)
                "Volume" -> (value as? Number)?.let { callbacks.onSetVolume(it.toDouble()) }
            }
        }

        override fun GetAll(interfaceName: String?): Map<String, Variant<*>> = when (interfaceName) {
            ROOT_IFACE -> mapOf(
                "CanQuit" to Variant(true),
                "CanRaise" to Variant(true),
                "HasTrackList" to Variant(false),
                "Identity" to Variant("PixelPlayer Extended"),
                "DesktopEntry" to Variant("pixelplayer-extended"),
                "SupportedUriSchemes" to Variant(listOf("file")),
                "SupportedMimeTypes" to Variant(listOf("audio/flac", "audio/mpeg", "audio/mp4", "audio/ogg", "audio/opus"))
            )
            PLAYER_IFACE -> mapOf(
                "PlaybackStatus" to Variant(playbackStatus()),
                "LoopStatus" to Variant(loopStatus()),
                "Rate" to Variant(1.0),
                "Shuffle" to Variant(shuffleEnabled),
                "Metadata" to Variant(buildMetadata(currentTrack)),
                "Volume" to Variant(volume),
                "Position" to Variant(callbacks.currentPositionUs()),
                "MinimumRate" to Variant(0.5),
                "MaximumRate" to Variant(2.0),
                "CanGoNext" to Variant(true),
                "CanGoPrevious" to Variant(true),
                "CanPlay" to Variant(true),
                "CanPause" to Variant(true),
                "CanSeek" to Variant(true),
                "CanControl" to Variant(true)
            )
            else -> emptyMap()
        }
    }

    override fun close() {
        isRegistered = false
        runCatching { mprisObject?.let { connection?.unExportObject(OBJECT_PATH) } }
        runCatching { connection?.close() }
        connection = null
        mprisObject = null
    }

    companion object {
        const val BUS_NAME = "org.mpris.MediaPlayer2.PixelPlayerExtended"
        const val OBJECT_PATH = "/org/mpris/MediaPlayer2"
        const val ROOT_IFACE = "org.mpris.MediaPlayer2"
        const val PLAYER_IFACE = "org.mpris.MediaPlayer2.Player"
    }
}
