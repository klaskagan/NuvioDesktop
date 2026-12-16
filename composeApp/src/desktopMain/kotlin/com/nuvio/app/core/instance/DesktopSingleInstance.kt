package com.nuvio.app.core.instance

import co.touchlab.kermit.Logger
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.openPrivateLockFile
import com.nuvio.app.core.storage.privateDirectory
import com.nuvio.app.core.storage.privateWrite
import java.awt.EventQueue
import java.awt.Frame
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardWatchEventKinds
import java.nio.file.WatchService
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.io.path.exists
import kotlin.io.path.name

/**
 * Keeps one normal copy of the app per data folder. The running copy holds `.instance.lock` in the
 * data folder. A second launch writes its arguments (a nuvio:// or stremio:// link) as a message
 * file into `.instance-inbox` and exits once the running copy has taken it; the running copy opens
 * the link and comes to the front. A message file needs no network port and only the current user
 * can write to the data folder.
 *
 * Development runs (`:composeApp:run`, review launches) never take the lock: they start beside the
 * installed app, and the stores merge their saves (see DesktopStorage.Store.savePending).
 */
internal object DesktopSingleInstance {
    private val log = Logger.withTag("DesktopSingleInstance")
    private var current: InstanceLock? = null

    /** True for a packaged app; false for a development run, which has a devName or no jpackage path. */
    fun holdsInstanceLock(appPath: String?, devName: String?): Boolean =
        !appPath.isNullOrBlank() && devName.isNullOrBlank()

    /**
     * Claims this data folder for this copy. False means the running copy took [args] and this copy
     * must exit. A development run always gets true and claims nothing.
     */
    fun claimOrHandOver(args: List<String>): Boolean {
        if (!holdsInstanceLock(System.getProperty("jpackage.app-path"), System.getProperty("nuvio.desktop.devName"))) {
            return true
        }
        val instance = InstanceLock(DesktopStorage.rootDir)
        val runs = runCatching { instance.claimOrHandOver(args) }
            .onFailure { error -> log.w(error) { "Single instance check failed; starting normally" } }
            .getOrDefault(true)
        if (runs && instance.isHeld) current = instance
        return runs
    }

    /** Starts taking launches handed over by later copies. Call once the app has set up AWT. */
    fun listen(onLaunch: (List<String>) -> Unit) {
        current?.listen { args ->
            EventQueue.invokeLater {
                onLaunch(args)
                bringAppWindowToFront()
            }
        }
    }

    private fun bringAppWindowToFront() {
        Frame.getFrames().filter(Frame::isVisible).forEach { frame ->
            if (frame.extendedState and Frame.ICONIFIED != 0) {
                frame.extendedState = frame.extendedState and Frame.ICONIFIED.inv()
            }
            frame.toFront()
            frame.requestFocus()
        }
    }

    const val LOCK_FILE = ".instance.lock"
    const val INBOX = ".instance-inbox"
    const val MESSAGE_SUFFIX = ".launch"
}

/** The instance lock of one data folder. Kept referenced while held: closing its channel releases it. */
internal class InstanceLock(
    private val dataDir: Path,
    private val handOverWaitMs: Long = HAND_OVER_WAIT_MS,
    private val staleMessageMs: Long = STALE_MESSAGE_MS,
) {
    private val log = Logger.withTag("DesktopSingleInstance")
    private val inbox: Path = dataDir.resolve(DesktopSingleInstance.INBOX)
    private var channel: FileChannel? = null
    private var held: FileLock? = null

    val isHeld: Boolean get() = held?.isValid == true

    /**
     * True when this copy holds the lock, or when the running copy did not take the hand-over in
     * time (this copy then runs beside it, as before, and loses no launch). False when the running
     * copy took [args].
     */
    fun claimOrHandOver(args: List<String>): Boolean {
        if (tryClaim()) return true
        privateDirectory(inbox)
        val message = inbox.resolve("${System.currentTimeMillis()}-${UUID.randomUUID()}${DesktopSingleInstance.MESSAGE_SUFFIX}")
        privateWrite(message, args.joinToString("\n").toByteArray(Charsets.UTF_8))
        try {
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(handOverWaitMs)
            while (System.nanoTime() < deadline) {
                if (!message.exists()) return false
                // The running copy quit before taking the message: this copy becomes the running one.
                if (tryClaim()) {
                    Files.deleteIfExists(message)
                    return true
                }
                Thread.sleep(POLL_MS)
            }
        } catch (error: Exception) {
            // Starting beside the running copy is only safe once the message is withdrawn: never both.
            if (withdraw(message)) throw error
            return false
        }
        // Not taken in time: withdraw it, unless it was taken just now.
        if (!withdraw(message)) return false
        log.w { "The running copy did not take the launch in time; starting beside it" }
        return true
    }

    /** True when [message] is gone and was not taken by the running copy. */
    private fun withdraw(message: Path): Boolean =
        runCatching { Files.deleteIfExists(message) }.getOrDefault(false)

    /**
     * Delivers each launch handed over from now on to [onLaunch] on a background thread. A message
     * left from before this copy started is delivered only when it is recent.
     */
    fun listen(onLaunch: (List<String>) -> Unit) {
        privateDirectory(inbox)
        val now = System.currentTimeMillis()
        messages().forEach { message ->
            val age = now - runCatching { Files.getLastModifiedTime(message).toMillis() }.getOrDefault(0L)
            if (age > staleMessageMs) Files.deleteIfExists(message)
        }
        Thread({ watchInbox(onLaunch) }, "nuvio-instance-inbox").apply {
            isDaemon = true
            start()
        }
    }

    fun release() {
        runCatching { held?.release() }
        runCatching { channel?.close() }
        held = null
        channel = null
    }

    private fun tryClaim(): Boolean {
        val opened = openPrivateLockFile(dataDir.resolve(DesktopSingleInstance.LOCK_FILE))
        val lock = try {
            opened.tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        }
        if (lock == null) {
            opened.close()
            return false
        }
        channel = opened
        held = lock
        return true
    }

    private fun watchInbox(onLaunch: (List<String>) -> Unit) {
        val watcher: WatchService? = runCatching {
            inbox.fileSystem.newWatchService().also { service ->
                inbox.register(service, StandardWatchEventKinds.ENTRY_CREATE)
            }
        }.getOrNull()
        while (true) {
            runCatching {
                messages().forEach { message -> take(message)?.let(onLaunch) }
            }.onFailure { error -> log.w(error) { "A handed-over launch could not be read" } }
            // The folder is also scanned on a timer, so a missed watch event only delays a launch.
            if (watcher == null) {
                Thread.sleep(POLL_MS * 10)
            } else {
                watcher.poll(POLL_MS * 10, TimeUnit.MILLISECONDS)?.let { key ->
                    key.pollEvents()
                    key.reset()
                }
            }
        }
    }

    /** Reads and deletes [message]; null when another reader took it first. */
    private fun take(message: Path): List<String>? {
        val text = runCatching { Files.readString(message) }.getOrNull() ?: return null
        if (!Files.deleteIfExists(message)) return null
        return text.lines().map(String::trim).filter(String::isNotEmpty)
    }

    private fun messages(): List<Path> =
        if (!inbox.exists()) {
            emptyList()
        } else {
            Files.list(inbox).use { entries ->
                entries.filter { it.name.endsWith(DesktopSingleInstance.MESSAGE_SUFFIX) }.sorted().toList()
            }
        }

    private companion object {
        const val HAND_OVER_WAIT_MS = 20_000L
        const val STALE_MESSAGE_MS = 60_000L
        const val POLL_MS = 50L
    }
}
