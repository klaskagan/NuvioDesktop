package com.nuvio.app.features.player.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.assertEquals

/**
 * NUVIO-BUG-159: an emoji in one track name emptied the whole track list on macOS and Linux, so choosing
 * another audio or subtitle track did nothing for that file. Runs like the other native live tests:
 * `NUVIO_QUALITY_NATIVE_TEST=1` after scripts/create-quality-test-fixtures.sh (headless Linux: Xvfb).
 */
class NativeEmojiTracksLiveTest {
    @Test fun tracksWithEmojiNamesAreListedAndCanBeChosen() = runBlocking {
        assumeTrue(System.getenv("NUVIO_QUALITY_NATIVE_TEST") == "1")
        assumeTrue(DesktopHostOs.current == DesktopHostOs.MACOS || DesktopHostOs.current == DesktopHostOs.LINUX)
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        if (DesktopHostOs.current == DesktopHostOs.LINUX) check(NativePlayerBridge.initGtkEarly()) { "GTK did not start: is DISPLAY set?" }
        val file = File("build/qa/quality/emoji-tracks.mkv").absoluteFile
        check(file.isFile) { "Run scripts/create-quality-test-fixtures.sh first" }
        DesktopPlaybackLocations.testFolders = listOf(file.parentFile)
        lateinit var frame: JFrame
        lateinit var player: NativePlayerController
        SwingUtilities.invokeAndWait {
            val host = NativePlayerHost()
            frame = JFrame("Emoji tracks").apply { add(host); setSize(640, 400); isVisible = true }
            player = NativePlayerController(host)
            player.attach(file.toURI().toString(), emptyMap(), true, 0, 0, false, onError = { message -> check(message == null) { "Fixture native load failed" } })
        }
        try {
            withTimeout(20_000) { while (player.snapshot().let { it.isLoading || it.durationMs <= 0 }) delay(50) }
            assertEquals(listOf("🇬🇧 English", "🇱🇹 Lietuvių"), player.getAudioTracks().map { it.label.substringBefore(" (") })
            assertEquals(30, player.getSubtitleTracks().count { it.label.startsWith("🇱🇹 Subtitle") })
            val handle = NativePlayerController::class.java.getDeclaredField("handle").apply { isAccessible = true }.getLong(player)
            assertEquals("🎬 Start", NativePlayerBridge.stringProperty(handle, "chapter-list/0/title"))

            player.selectAudioTrack(1)
            withTimeout(5_000) { while (player.getAudioTracks().singleOrNull { it.isSelected }?.index != 1) delay(50) }
            player.selectSubtitleTrack(4)
            withTimeout(5_000) { while (player.getSubtitleTracks().singleOrNull { it.isSelected }?.index != 4) delay(50) }
        } finally {
            SwingUtilities.invokeAndWait { player.dispose(); frame.dispose() }
        }
    }
}
