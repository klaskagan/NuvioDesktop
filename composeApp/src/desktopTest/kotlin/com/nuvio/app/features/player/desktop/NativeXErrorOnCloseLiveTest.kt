package com.nuvio.app.features.player.desktop

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.assertTrue

/**
 * libmpv puts back Xlib's default error handler while a player closes, and that one ends the process
 * on any X error, whichever thread and connection it belongs to. AWT and GTK get harmless ones all the
 * time (a picture or window already gone), so closing a player now and then closed Nuvio (NUVIO-BUG-198).
 *
 * Here another X connection makes harmless errors without a pause while players open and close.
 * Unfixed, the test JVM exits with code 1 and "X Error of failed request" in its output.
 * Linux only, headless under Xvfb with `DISPLAY` set.
 */
class NativeXErrorOnCloseLiveTest {
    @Test fun anXErrorWhileAPlayerClosesDoesNotEndTheApp() = runBlocking {
        assumeTrue(System.getenv("NUVIO_QUALITY_NATIVE_TEST") == "1")
        assumeTrue(DesktopHostOs.current == DesktopHostOs.LINUX)
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        check(NativePlayerBridge.initGtkEarly()) { "GTK did not start: is DISPLAY set?" }
        val file = File("build/qa/quality/720p.mkv").absoluteFile
        DesktopPlaybackLocations.testFolders = listOf(file.parentFile)
        check(file.isFile) { "Run scripts/create-quality-test-fixtures.sh first" }

        val x11 = Native.load("X11", X11Errors::class.java, mapOf(Library.OPTION_OPEN_FLAGS to RTLD_LAZY))
        val running = AtomicBoolean(true)
        val errors = AtomicLong()
        val errorMaker = Thread({
            val display = checkNotNull(x11.XOpenDisplay(null)) { "no second X connection" }
            while (running.get()) {
                x11.XFreePixmap(display, NativeLong(NO_SUCH_PIXMAP))
                x11.XSync(display, 0)
                errors.incrementAndGet()
            }
            x11.XCloseDisplay(display)
        }, "x-error-maker").apply { isDaemon = true }
        try {
            repeat(CYCLES) { cycle ->
                openAndClose(file, cycle) {
                    // The first player's bridge call has put the app's handler in place by now.
                    if (!errorMaker.isAlive) errorMaker.start()
                    val before = errors.get()
                    withTimeout(5_000) { while (errors.get() < before + 10) delay(5) }
                }
            }
        } finally {
            running.set(false)
            errorMaker.join(5_000)
        }
        assertTrue(errors.get() > 0, "no X error was made")
    }

    private suspend fun openAndClose(file: File, cycle: Int, whilePlaying: suspend () -> Unit) {
        lateinit var frame: JFrame
        lateinit var player: NativePlayerController
        SwingUtilities.invokeAndWait {
            val host = NativePlayerHost()
            frame = JFrame("X error on close $cycle").apply { add(host); setSize(640, 400); isVisible = true }
            player = NativePlayerController(host)
            player.attach(file.toURI().toString(), emptyMap(), true, 0, 0, false, onError = { message -> check(message == null) { "Fixture native load failed" } })
        }
        try {
            withTimeout(20_000) { while (player.snapshot().run { isLoading || durationMs <= 0 }) delay(50) }
            whilePlaying()
            SwingUtilities.invokeAndWait { player.dispose() }
            val closing = NativePlayerController::class.java.getDeclaredField("disposeInFlight").apply { isAccessible = true }.get(player) as Thread?
            closing?.join(20_000)
        } finally {
            SwingUtilities.invokeAndWait { frame.dispose() }
        }
    }

    @Suppress("FunctionName")
    private interface X11Errors : Library {
        fun XOpenDisplay(name: String?): Pointer?
        fun XFreePixmap(display: Pointer, pixmap: NativeLong): Int
        fun XSync(display: Pointer, discard: Int): Int
        fun XCloseDisplay(display: Pointer): Int
    }

    private companion object {
        const val CYCLES = 3
        const val NO_SUCH_PIXMAP = 0x7fffffffL
        /** Not JNA's default, which would make libX11 global and change which functions libraries find. */
        const val RTLD_LAZY = 1
    }
}
