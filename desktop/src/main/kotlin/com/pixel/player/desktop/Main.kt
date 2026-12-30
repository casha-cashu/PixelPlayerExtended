package com.pixel.player.desktop

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.pixel.player.desktop.state.DesktopPlayerController
import com.pixel.player.desktop.state.RightPaneTab
import com.pixel.player.desktop.ui.DesktopApp
import java.awt.Dimension
import java.awt.Window as AwtWindow
import javax.imageio.ImageIO

fun main() = application {
    val iconBitmap = remember {
        runCatching {
            val stream = Thread.currentThread().contextClassLoader.getResourceAsStream("icons/pixelplayer_extended.png")
                ?: return@runCatching null
            ImageIO.read(stream)?.toComposeImageBitmap()
        }.getOrNull()
    }

    var awtWindow: AwtWindow? = null
    val controller = remember {
        DesktopPlayerController(
            onRequestRaise = { awtWindow?.toFront() },
            onRequestQuit = { exitApplication() }
        )
    }

    DisposableEffect(Unit) {
        onDispose { controller.close() }
    }

    val windowState = rememberWindowState(
        size = DpSize(1360.dp, 840.dp),
        position = WindowPosition.PlatformDefault
    )

    Window(
        onCloseRequest = {
            controller.close()
            exitApplication()
        },
        state = windowState,
        title = "PixelPlayer Extended",
        icon = iconBitmap?.let { BitmapPainter(it) },
        onPreviewKeyEvent = { event ->
            if (event.type != KeyEventType.KeyDown) return@Window false
            when {
                event.isCtrlPressed && event.key == Key.K -> {
                    controller.focusSearch()
                    true
                }
                event.key == Key.Escape -> {
                    when {
                        controller.uiState.value.showFetchLyricsDialog -> {
                            controller.dismissLyricsSearchDialog()
                            true
                        }
                        controller.uiState.value.isFullscreenLyrics -> {
                            controller.setFullscreenLyrics(false)
                            true
                        }
                        controller.uiState.value.searchQuery.isNotEmpty() -> {
                            controller.setSearchQuery("")
                            true
                        }
                        else -> false
                    }
                }
                else -> false
            }
        },
        onKeyEvent = { event ->
            // Fires ONLY when the focused Compose TextField/control did not consume the key!
            if (event.type != KeyEventType.KeyDown) return@Window false
            when (event.key) {
                Key.Spacebar -> {
                    if (!event.isCtrlPressed) {
                        controller.togglePlayPause()
                        true
                    } else false
                }
                Key.DirectionRight -> {
                    if (event.isShiftPressed) controller.playNext() else controller.seekRelative(5_000L)
                    true
                }
                Key.DirectionLeft -> {
                    if (event.isShiftPressed) controller.playPrevious() else controller.seekRelative(-5_000L)
                    true
                }
                Key.DirectionUp -> { controller.adjustVolume(0.05f); true }
                Key.DirectionDown -> { controller.adjustVolume(-0.05f); true }
                Key.M -> { controller.toggleMute(); true }
                Key.L -> { controller.toggleRightPane(RightPaneTab.LYRICS); true }
                Key.Q -> { controller.toggleRightPane(RightPaneTab.QUEUE); true }
                Key.F -> {
                    controller.setFullscreenLyrics(!controller.uiState.value.isFullscreenLyrics)
                    true
                }
                else -> false
            }
        }
    ) {
        awtWindow = window
        window.minimumSize = Dimension(820, 560)
        DesktopApp(controller = controller, appIcon = iconBitmap)
    }
}
