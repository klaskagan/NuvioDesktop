package com.nuvio.app.features.player.desktop

import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The C++ helpers in `native/shared` that need no player, compiled and run on the host (macOS and Linux).
 * The Windows bridge cannot be built there, so its shutdown wait is tested through the header it uses.
 */
class NativeSharedHelpersTest {
    @Test fun stringsAndBoundedJoin() {
        assumeTrue(DesktopHostOs.current != DesktopHostOs.WINDOWS)
        val jni = File(System.getProperty("java.home"), "include")
        assumeTrue("no JDK headers", File(jni, "jni.h").isFile)
        val platform = if (DesktopHostOs.current == DesktopHostOs.MACOS) "darwin" else "linux"
        val binary = File.createTempFile("nuvio-shared-helpers", "").apply { deleteOnExit() }
        run("c++", "-std=c++17", "-Wall", "-Werror", "-pthread", "-I$jni", "-I$jni/$platform", "src/desktopTest/native/shared_helpers_test.cpp", "-o", binary.path)
        assertEquals("ok", run(binary.path).trim())
    }

    /** NUVIO-BUG-159: JNI's UTF calls are not UTF-8. Only fixed ASCII text may use them. */
    @Test fun textFromAFileNeverGoesThroughModifiedUtf8() {
        val native = File("src/desktopMain/native")
        val calls = listOf("linux/player_bridge.cpp", "macos/player_bridge.mm", "windows/player_bridge.cpp", "shared/quality_bridge.h", "shared/seek_thumbnailer.h")
            .flatMap { path -> Regex("""NewStringUTF\(([^)]*)\)""").findAll(File(native, path).readText()).map { path to it.groupValues[1] } }
        val fixedText = setOf("\"\"", "\"[]\"", "type", "action", "type.UTF8String")
        assertTrue(calls.all { it.second in fixedText }, "NewStringUTF with text that may hold an emoji: ${calls.filter { it.second !in fixedText }}")
    }

    /** NUVIO-BUG-165: the page tick reads the track lists only after mpv reported a change. */
    @Test fun theControlsTickDoesNotRereadUnchangedTracks() {
        val native = File("src/desktopMain/native")
        for ((path, tick) in listOf("linux/player_bridge.cpp" to "gboolean pushPlayerUpdate(gpointer data) {", "windows/player_bridge.cpp" to "    void syncControls() {")) {
            val bridge = File(native, path).readText()
            val body = bridge.substringAfter(tick).substringBefore("ubtitleTracks").also { assertTrue(it.length > 200, path) }
            assertTrue("tracksChanged.exchange(false)" in body, "$path reads the tracks on every tick")
            assertTrue("\"track-list\", MPV_FORMAT_NONE" in bridge && "MPV_EVENT_PROPERTY_CHANGE" in bridge, "$path never hears of a track change")
        }
    }

    private fun run(vararg command: String): String {
        val process = ProcessBuilder(*command).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        assertTrue(process.waitFor(60, TimeUnit.SECONDS), "${command.first()} hung")
        assertEquals(0, process.exitValue(), output)
        return output
    }
}
