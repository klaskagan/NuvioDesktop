package com.nuvio.app.features.player

import com.nuvio.app.features.player.desktop.DesktopHostOs
import org.junit.Assume.assumeTrue
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-163: closing Nuvio during a video could leave its sleep lock behind until logout, because
 * the command that holds the lock did not end with the app. The app's end closes the pipe to it.
 */
class LinuxSleepInhibitTest {
    @Test fun theSleepLockEndsWithTheAppThatHoldsIt() {
        assumeTrue(DesktopHostOs.current != DesktopHostOs.WINDOWS)
        val command = linuxSleepInhibitCommand()
        assertEquals("systemd-inhibit", command.first())
        // systemd-inhibit holds the lock until the command after its options ends.
        val holder = ProcessBuilder(command.drop(1).dropWhile { it.startsWith("--") }).start()
        try {
            // A real wait: it must hold on for as long as the app lives.
            assertTrue(!holder.waitFor(300, TimeUnit.MILLISECONDS), "the lock is dropped while the video still plays")
            holder.outputStream.close()
            assertTrue(holder.waitFor(5, TimeUnit.SECONDS), "the lock outlives the app")
        } finally {
            holder.destroyForcibly()
        }
    }
}
