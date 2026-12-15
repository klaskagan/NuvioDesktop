package com.nuvio.app.core.instance

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.attribute.FileTime
import java.util.concurrent.CompletableFuture
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.io.path.listDirectoryEntries
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-136: a second normal launch hands its link to the running copy instead of running a
 * second app on the same data; development runs never take the instance lock.
 */
class DesktopSingleInstanceTest {
    private val directories = mutableListOf<Path>()
    private val locks = mutableListOf<InstanceLock>()
    private val processes = mutableListOf<Process>()

    @Test
    fun only_a_packaged_launch_takes_the_instance_lock() {
        assertTrue(DesktopSingleInstance.holdsInstanceLock(appPath = "/opt/nuvio/bin/Nuvio", devName = null))
        assertFalse(DesktopSingleInstance.holdsInstanceLock(appPath = null, devName = null), "a :composeApp:run launch")
        assertFalse(DesktopSingleInstance.holdsInstanceLock(appPath = "/opt/nuvio/bin/Nuvio", devName = "review"))
    }

    @Test
    fun a_second_launch_hands_its_link_to_the_running_copy_in_another_process() {
        val dataDir = tempDirectory("instance-handover")
        val running = startRunningCopy(dataDir, listen = true)
        val output = running.inputStream.bufferedReader()
        assertEquals(RUNNING_COPY_READY, output.readLine(), "running copy did not start")

        val link = "nuvio://meta?type=movie&id=tt0111161"
        assertFalse(lock(dataDir).claimOrHandOver(listOf(link)), "the second launch kept running")
        val received = CompletableFuture.supplyAsync { output.readLine() }.get(30, TimeUnit.SECONDS)
        assertEquals("$LAUNCH_PREFIX$link", received)

        running.destroyForcibly()
        running.waitFor(30, TimeUnit.SECONDS)
        assertTrue(lock(dataDir).claimOrHandOver(emptyList()), "the lock of a quit copy was not free")
    }

    @Test
    fun a_launch_the_running_copy_does_not_take_in_time_starts_beside_it() {
        val dataDir = tempDirectory("instance-not-taken")
        val running = startRunningCopy(dataDir, listen = false)
        assertEquals(RUNNING_COPY_READY, running.inputStream.bufferedReader().readLine(), "running copy did not start")

        val second = InstanceLock(dataDir, handOverWaitMs = 300).also(locks::add)
        assertTrue(second.claimOrHandOver(listOf("nuvio://meta?type=movie&id=tt0111161")))
        assertFalse(second.isHeld)
        assertEquals(emptyList(), dataDir.resolve(DesktopSingleInstance.INBOX).listDirectoryEntries())
    }

    @Test
    fun an_old_launch_left_in_the_inbox_is_not_opened_at_start() {
        val dataDir = tempDirectory("instance-stale")
        val inbox = Files.createDirectories(dataDir.resolve(DesktopSingleInstance.INBOX))
        val old = inbox.resolve("1-old${DesktopSingleInstance.MESSAGE_SUFFIX}")
        Files.writeString(old, "nuvio://old")
        Files.setLastModifiedTime(old, FileTime.fromMillis(System.currentTimeMillis() - 10 * 60_000L))

        val running = lock(dataDir)
        assertTrue(running.claimOrHandOver(emptyList()))
        assertTrue(running.isHeld)
        val launches = LinkedBlockingQueue<List<String>>()
        running.listen(launches::add)

        assertFalse(InstanceLock(dataDir).also(locks::add).claimOrHandOver(listOf("nuvio://new")), "not handed over")
        assertEquals(listOf("nuvio://new"), launches.poll(30, TimeUnit.SECONDS))
        assertNull(launches.poll(200, TimeUnit.MILLISECONDS), "the old launch was opened")
        assertFalse(Files.exists(old))
    }

    private fun lock(dataDir: Path): InstanceLock = InstanceLock(dataDir).also(locks::add)

    private fun startRunningCopy(dataDir: Path, listen: Boolean): Process {
        val java = ProcessHandle.current().info().command()
            .orElse(Paths.get(System.getProperty("java.home"), "bin", "java").toString())
        return ProcessBuilder(
            java,
            "-cp",
            System.getProperty("java.class.path"),
            DesktopRunningCopyProcess::class.java.name,
            dataDir.toString(),
            listen.toString(),
        ).redirectError(ProcessBuilder.Redirect.INHERIT).start().also(processes::add)
    }

    private fun tempDirectory(prefix: String): Path =
        Files.createTempDirectory(prefix).also { directory -> directories.add(directory) }

    @AfterTest
    fun cleanUp() {
        locks.forEach(InstanceLock::release)
        processes.forEach { process ->
            process.destroyForcibly()
            process.waitFor(30, TimeUnit.SECONDS)
        }
        directories.forEach { directory -> directory.toFile().deleteRecursively() }
    }

    internal companion object {
        const val RUNNING_COPY_READY = "ready"
        const val LAUNCH_PREFIX = "launch:"
    }
}

/** The running copy of the app: holds the instance lock and prints each handed-over launch. */
object DesktopRunningCopyProcess {
    @JvmStatic
    fun main(args: Array<String>) {
        val lock = InstanceLock(Paths.get(args[0]))
        check(lock.claimOrHandOver(emptyList()) && lock.isHeld) { "running copy could not take the lock" }
        if (args[1].toBoolean()) {
            lock.listen { launch ->
                println(DesktopSingleInstanceTest.LAUNCH_PREFIX + launch.joinToString(" "))
                System.out.flush()
            }
        }
        println(DesktopSingleInstanceTest.RUNNING_COPY_READY)
        System.out.flush()
        Thread.sleep(Long.MAX_VALUE)
    }
}
