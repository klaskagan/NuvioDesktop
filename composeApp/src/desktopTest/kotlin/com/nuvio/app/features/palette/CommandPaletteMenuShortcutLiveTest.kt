package com.nuvio.app.features.palette

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import com.nuvio.app.features.player.desktop.DesktopHostOs
import com.nuvio.app.features.player.desktop.MacosAppMenuBar
import java.awt.GraphicsEnvironment
import java.awt.event.KeyEvent
import java.util.concurrent.atomic.AtomicInteger
import javax.swing.SwingUtilities
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals

/**
 * File › Command Palette… shows ⌘K while Main.kt's window key handler toggles the palette. A press
 * must toggle it once: the handler consumes the key, so the menu accelerator must not fire as well.
 * Opt-in (NUVIO_PALETTE_MENU_LIVE_TEST=1) because it opens a real macOS window.
 */
@OptIn(ExperimentalComposeUiApi::class)
class CommandPaletteMenuShortcutLiveTest {
    @Test
    fun commandKTogglesOnceWithTheMenuItemInstalled() {
        assumeTrue(System.getenv("NUVIO_PALETTE_MENU_LIVE_TEST") == "1")
        assumeTrue(!GraphicsEnvironment.isHeadless() && DesktopHostOs.current == DesktopHostOs.MACOS)
        val windowHandler = AtomicInteger()
        val menuItem = AtomicInteger()
        lateinit var window: ComposeWindow
        SwingUtilities.invokeAndWait {
            window = ComposeWindow().apply {
                setSize(400, 300)
                isAlwaysOnTop = true
                setContent(
                    onPreviewKeyEvent = { event ->
                        if (event.type == KeyEventType.KeyDown && event.isMetaPressed && event.key == Key.K) {
                            windowHandler.incrementAndGet()
                            true
                        } else {
                            false
                        }
                    },
                ) {
                    MacosAppMenuBar(onCloseRequest = {}, onMinimizeRequest = {}, onCommandPaletteRequest = { menuItem.incrementAndGet() })
                    val focus = remember { FocusRequester() }
                    Box(Modifier.fillMaxSize().focusRequester(focus).focusable())
                    LaunchedEffect(Unit) { focus.requestFocus() }
                }
                isVisible = true
                toFront()
                requestFocus()
            }
        }
        try {
            Thread.sleep(1500)
            SwingUtilities.invokeAndWait {
                // The test JVM is a UI element and never becomes the active app, so send the key to the
                // component Compose listens on (it owns focus in the real app window).
                val target = requireNotNull(composeKeyComponent(window)) { "no Compose key component" }
                val now = System.currentTimeMillis()
                target.dispatchEvent(KeyEvent(target, KeyEvent.KEY_PRESSED, now, KeyEvent.META_DOWN_MASK, KeyEvent.VK_K, 'k'))
                target.dispatchEvent(KeyEvent(target, KeyEvent.KEY_RELEASED, now + 20, KeyEvent.META_DOWN_MASK, KeyEvent.VK_K, 'k'))
            }
            Thread.sleep(300)
            val counts = "window handler ${windowHandler.get()}, menu item ${menuItem.get()}"
            assertEquals(1, windowHandler.get(), "the window handler takes ⌘K ($counts)")
            assertEquals(0, menuItem.get(), "the menu accelerator must not toggle a second time ($counts)")
        } finally {
            SwingUtilities.invokeAndWait { window.dispose() }
        }
    }

    private fun composeKeyComponent(root: java.awt.Component): java.awt.Component? {
        if (root.keyListeners.isNotEmpty()) return root
        if (root is java.awt.Container) {
            for (child in root.components) composeKeyComponent(child)?.let { return it }
        }
        return null
    }
}
