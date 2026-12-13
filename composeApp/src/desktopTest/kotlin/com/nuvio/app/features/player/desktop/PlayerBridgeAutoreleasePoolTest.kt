package com.nuvio.app.features.player.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every JNI entry point of the macOS bridge opens an autorelease pool first, because the JVM
 * thread that calls it never drains one (NUVIO-BUG-124). This catches a new entry point added
 * without it; NativeBridgeAutoreleaseLiveTest measures the real heap.
 */
class PlayerBridgeAutoreleasePoolTest {
    private val bridge = File("src/desktopMain/native/macos/player_bridge.mm").readText()

    @Test
    fun everyJniEntryPointOpensAnAutoreleasePoolFirst() {
        val entryPoints = Regex("""extern "C" JNIEXPORT [^{;]*?(Java_\w+)\s*\([^{;]*?\)\s*\{\s*([^\n]*)""")
            .findAll(bridge).map { it.groupValues[1] to it.groupValues[2].trim() }.toList()
        assertEquals(Regex("""\bJNIEXPORT\b""").findAll(bridge).count(), entryPoints.size, "every JNIEXPORT was read")
        assertTrue(entryPoints.size > 50, "found ${entryPoints.size} entry points")
        val missing = entryPoints.filter { it.second != "JniAutoreleasePool pool;" }.map { it.first }
        assertTrue(missing.isEmpty(), "JNI entry points without `JniAutoreleasePool pool;` as their first statement: $missing")
    }

    @Test
    fun theSecondSubtitlePassDoesNotUseTheBridgeTrackListing() {
        val controller = File("src/desktopMain/kotlin/com/nuvio/app/features/player/desktop/NativePlayerController.kt").readText()
        val pass = controller.substringAfter("private fun reconcileSecondarySubtitle(").substringBefore("private fun publishSecondarySubtitle(")
        assertTrue(pass.length > 200 && "readQualityTracks(::qualityGet)" in pass, pass)
        // Twice a second for as long as the player is open: mpv's own list, not the JSON listing.
        assertTrue("TracksJson" !in pass && "decodeTracks" !in pass, pass)
    }
}
