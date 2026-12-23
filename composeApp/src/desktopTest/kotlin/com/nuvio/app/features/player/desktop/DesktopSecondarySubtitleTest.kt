package com.nuvio.app.features.player.desktop

import com.nuvio.app.features.player.SecondarySubtitleSource
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Future
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** NUVIO-BUG-157: the second subtitle gives up on a dead file and does not poll while nothing moves. */
class DesktopSecondarySubtitleTest {
    private val time = FakeTime()
    private val player = FakePlayer()
    private val subtitle = DesktopSecondarySubtitle(player, nowMs = { time.nowMs }, schedule = time::schedule)

    @Test
    fun aDeadLinkIsGivenUpAfterThreeDownloads() {
        var unavailable = 0
        subtitle.onPlayback(isPlaying = true, isLoading = false)
        subtitle.select(SecondarySubtitleSource.External(URL)) { unavailable++ }

        time.advance(60_000L)

        assertEquals(3, player.copyRequests)
        assertEquals(1, unavailable)
        assertNull(subtitle.source)
        assertTrue(time.idle, "the given up subtitle still polls")
    }

    @Test
    fun aFileMpvRefusesIsGivenUpAfterThreeAdds() {
        player.copy = "/copies/broken.srt"
        var unavailable = 0
        subtitle.onPlayback(isPlaying = true, isLoading = false)
        subtitle.select(SecondarySubtitleSource.External(URL)) { unavailable++ }

        time.advance(60_000L)

        assertEquals(3, player.adds)
        assertEquals(1, unavailable)
    }

    @Test
    fun aVideoThatLoadsSlowlyDoesNotUseUpTheTries() {
        player.copy = "/copies/good.srt"
        var unavailable = 0
        subtitle.onPlayback(isPlaying = false, isLoading = true)
        subtitle.select(SecondarySubtitleSource.External(URL)) { unavailable++ }
        time.advance(40_000L)

        player.acceptsFiles = true
        subtitle.onPlayback(isPlaying = true, isLoading = false)
        time.advance(6_000L)

        assertEquals(0, unavailable)
        assertEquals(FakePlayer.TRACK_ID, subtitle.trackId)
        assertEquals("text", player.shown)
    }

    @Test
    fun aDroppedTrackIsLoadedAgainAndASlowDownloadIsNotRepeated() {
        player.pendingCopy = CompletableFuture<String>()
        player.acceptsFiles = true
        subtitle.onPlayback(isPlaying = true, isLoading = false)
        subtitle.select(SecondarySubtitleSource.External(URL)) { error("given up") }
        time.advance(30_000L)
        assertEquals(1, player.copyRequests)

        player.copy = "/copies/good.srt"
        repeat(5) {
            time.advance(6_000L)
            assertEquals(FakePlayer.TRACK_ID, subtitle.trackId)
            player.loaded = null // a main subtitle change removes every addon file
        }
    }

    @Test
    fun pausedOrMinimizedPassesAreRareAndPlayingAgainIsPrompt() {
        player.copy = "/copies/good.srt"
        player.acceptsFiles = true
        subtitle.onPlayback(isPlaying = true, isLoading = false)
        subtitle.select(SecondarySubtitleSource.External(URL)) {}
        time.advance(2_000L)

        assertTrue(time.passesIn(10_000L) >= 200, "the text must follow the video while it plays")
        subtitle.onPlayback(isPlaying = false, isLoading = false)
        time.advance(1_000L)
        val paused = time.passesIn(10_000L)
        assertTrue(paused <= 20, "$paused passes in 10 s while paused")

        player.text = "next"
        subtitle.onPlayback(isPlaying = true, isLoading = false)
        time.advance(0L)
        assertEquals("next", player.shown)

        player.isOnScreen = false
        time.advance(1_000L)
        val minimized = time.passesIn(10_000L)
        assertTrue(minimized <= 20, "$minimized passes in 10 s while minimized")
    }

    @Test
    fun aSnapshotDoesNotWaitForAPassThatIsReadingThePlayer() {
        player.copy = "/copies/good.srt"
        subtitle.select(SecondarySubtitleSource.External(URL)) {}
        var waited: Boolean? = null
        // The snapshot may hold the player's lock, which the pass needs to go on: waiting is a deadlock.
        player.onCommand = {
            player.onCommand = {}
            val snapshot = kotlin.concurrent.thread(isDaemon = true) { subtitle.onPlayback(isPlaying = true, isLoading = false) }
            snapshot.join(2_000L)
            waited = snapshot.isAlive
        }

        time.advance(1_000L)

        assertEquals(false, waited)
    }

    @Test
    fun turningItOffClearsTheTextAndEndsThePasses() {
        player.copy = "/copies/good.srt"
        player.acceptsFiles = true
        subtitle.onPlayback(isPlaying = true, isLoading = false)
        subtitle.select(SecondarySubtitleSource.External(URL)) {}
        time.advance(2_000L)
        assertEquals("text", player.shown)

        subtitle.select(null)

        assertEquals("", player.shown)
        assertEquals("no", player.properties["secondary-sid"])
        assertNull(player.loaded)
        assertTrue(time.idle)
    }

    private class FakeTime {
        var nowMs = 1_000_000L
        private var passes = 0
        private val queue = mutableListOf<Task>()
        val idle: Boolean get() = queue.none { !it.isCancelled }

        private class Task(val dueMs: Long, val run: () -> Unit) : CompletableFuture<Unit>()

        fun schedule(delayMs: Long, run: () -> Unit): Future<*> = Task(nowMs + delayMs, run).also { queue += it }

        fun advance(ms: Long) {
            val end = nowMs + ms
            while (true) {
                val next = queue.filter { !it.isCancelled && it.dueMs <= end }.minByOrNull { it.dueMs } ?: break
                queue -= next
                nowMs = maxOf(nowMs, next.dueMs)
                passes++
                next.run()
            }
            nowMs = end
        }

        fun passesIn(ms: Long): Int = passes.let { before -> advance(ms); passes - before }
    }

    private class FakePlayer : DesktopSecondarySubtitle.Player {
        var copy: String? = null
        var pendingCopy: CompletableFuture<String>? = null
        var copyRequests = 0
        var adds = 0
        var acceptsFiles = false
        var loaded: String? = null
        var text = "text"
        var shown: String? = null
        var onCommand: () -> Unit = {}
        val properties = mutableMapOf<String, String>()
        override val handle = 42L
        override var isOnScreen = true

        override fun get(property: String): String = when (property) {
            "track-list" -> loaded?.let { """[{"id":$TRACK_ID,"type":"sub","external":true,"external-filename":"$it"}]""" } ?: "[]"
            "secondary-sub-text" -> text
            else -> properties[property].orEmpty()
        }
        override fun set(property: String, value: String): Boolean { properties[property] = value; return true }
        override fun command(vararg args: String): Boolean {
            onCommand()
            when (args[0]) {
                "sub-add" -> { adds++; if (acceptsFiles) loaded = args[1] }
                "sub-remove" -> loaded = null
            }
            return true
        }
        override fun isAllowedLocalFile(location: String) = true
        override fun readyCopy(url: String) = copy
        override fun requestCopy(url: String): Future<*> {
            copyRequests++
            return assertNotNull(pendingCopy ?: CompletableFuture.failedFuture<String>(java.io.IOException("HTTP 404")))
        }
        override fun show(handle: Long, text: String, mainLines: Int) { shown = text }

        companion object { const val TRACK_ID = 7 }
    }

    private companion object { const val URL = "https://addon.example/second.srt" }
}
