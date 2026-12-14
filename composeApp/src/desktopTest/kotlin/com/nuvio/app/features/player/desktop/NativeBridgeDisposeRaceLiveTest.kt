package com.nuvio.app.features.player.desktop

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.swing.JFrame
import javax.swing.SwingUtilities
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A player handle is read on one thread while another thread disposes it. `snapshot()` keeps the
 * handle it read first for a dozen bridge calls, and a buffered quality promotion disposes that
 * handle on the teardown thread in the middle of them. The bridge then retained a freed player
 * and the JVM died with SIGSEGV in `objc_retain` inside `stringProperty` (NUVIO-BUG-125).
 *
 * Readers here keep calling the bridge with the captured handle before, during and after the
 * production teardown path. Unfixed, the test JVM crashes. Fixed, a disposed handle reads as empty.
 *
 * The Linux and Windows bridges turned the handle straight back into the player the same way
 * (NUVIO-BUG-128): Linux cast it to a Player and freed that while calls were still in mpv, Windows
 * read a heap shared_ptr holder that dispose deleted. The live test runs on macOS and Linux
 * (headless Linux: under Xvfb, `DISPLAY` set); the source checks cover all three bridges.
 */
class NativeBridgeDisposeRaceLiveTest {
    @Test fun readsWithAHandleBeingDisposedOnAnotherThreadNeverTouchTheFreedPlayer() = runBlocking {
        assumeTrue(System.getenv("NUVIO_QUALITY_NATIVE_TEST") == "1")
        assumeTrue(DesktopHostOs.current == DesktopHostOs.MACOS || DesktopHostOs.current == DesktopHostOs.LINUX)
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        // Main.kt does this before AWT loads; without it GTK can fail on the bridge's own thread.
        if (DesktopHostOs.current == DesktopHostOs.LINUX) check(NativePlayerBridge.initGtkEarly()) { "GTK did not start: is DISPLAY set?" }
        val file = File("build/qa/quality/720p.mkv").absoluteFile
        DesktopPlaybackLocations.testFolders = listOf(file.parentFile)
        check(file.isFile) { "Run scripts/create-quality-test-fixtures.sh first" }
        repeat(CYCLES) { cycle -> disposeWhileReading(file, cycle) }
    }

    /** Needs no native player, so it runs everywhere: an entry point that reaches the player without PlayerCall fails here. */
    @Test fun everyEntryPointResolvesItsPlayerHandleThroughTheRegistry() {
        val bridge = File("src/desktopMain/native/macos/player_bridge.mm").readText()
        assertTrue(Regex("""__bridge\w*\s+MpvWebPlayer\s*\*\s*\)[^;]*handle""").find(bridge) == null, "a handle is cast to MpvWebPlayer")
        assertTrue("CFBridgingRetain(player)" !in bridge && "return registerPlayer(player);" in bridge)
        assertEveryEntryPointUsesPlayerCall(bridge, playerType = "MpvWebPlayer", minimum = 50)
    }

    /** NUVIO-BUG-128: the Linux bridge cast the handle to a Player and deleted it under calls in flight. */
    @Test fun linuxEntryPointsResolveTheirPlayerHandleThroughTheRegistry() {
        val bridge = File("src/desktopMain/native/linux/player_bridge.cpp").readText()
        // No cast to Player at all: GTK callbacks get their Player* through static_cast of gpointer data.
        assertTrue(Regex("""reinterpret_cast<\s*Player\s*\*\s*>""").find(bridge) == null, "something is cast to Player")
        assertTrue("asPlayer(" !in bridge, "asPlayer still turns a handle into a Player")
        assertUsesSharedRegistry(bridge, "using PlayerRegistry = NuvioPlayerRegistry<Player *>;")
        assertEveryEntryPointUsesPlayerCall(bridge, playerType = "Player", minimum = 35)
    }

    /**
     * NUVIO-BUG-128: the Windows bridge dereferenced a heap shared_ptr holder that dispose deleted, and its
     * PiP window kept that address as a window property. Not compiled on Linux or macOS: only this source
     * check runs there, and the registry it uses is the one the Linux live test exercises.
     */
    @Test fun windowsEntryPointsResolveTheirPlayerHandleThroughTheRegistry() {
        val bridge = File("src/desktopMain/native/windows/player_bridge.cpp").readText()
        assertTrue("new std::shared_ptr<WindowsMpvWebPlayer>" !in bridge, "a handle is a heap shared_ptr holder")
        assertTrue(Regex("""reinterpret_cast<\s*std::shared_ptr""").find(bridge) == null, "something is cast to a shared_ptr")
        assertTrue(Regex("""(?:reinterpret|static)_cast<[^>]*WindowsMpvWebPlayer[^>]*>\s*\(\s*\w*[hH]andle\b""").find(bridge) == null, "a handle is cast to WindowsMpvWebPlayer")
        assertTrue("playerFromHandle(" !in bridge, "playerFromHandle still dereferences the handle")
        assertUsesSharedRegistry(bridge, "using PlayerRegistry = NuvioPlayerRegistry<std::shared_ptr<WindowsMpvWebPlayer>>;")
        assertEveryEntryPointUsesPlayerCall(bridge, playerType = "player", minimum = 35)
        // The PiP window callbacks are not JNI entry points: each handle they read from NuvioPipPlayer goes through PlayerCall.
        val pipReads = Regex("""jlong (\w+) = static_cast<jlong>\(reinterpret_cast<intptr_t>\(playerProp\)\);\s*PlayerCall call\(\1\);""").findAll(bridge).count()
        assertTrue(pipReads == 3 && Regex("""GetPropW\(hwnd, L"NuvioPipPlayer"\)""").findAll(bridge).count() == pipReads, "a PiP window callback reads its player without PlayerCall")
    }

    /** The registry both C++ bridges share: dispose waits for calls in flight, and QualityMpv holds a call open. */
    private fun assertUsesSharedRegistry(bridge: String, registry: String) {
        val shared = File("src/desktopMain/native/shared/player_registry.h").readText()
        assertTrue("callsFinished_.wait(" in shared && Regex("""class QualityMpv \{.*?\bCall call_;""", RegexOption.DOT_MATCHES_ALL).containsMatchIn(shared), "the shared registry lost its wait or QualityMpv's call")
        assertTrue("#include \"../shared/player_registry.h\"" in bridge && registry in bridge, "the bridge does not use the shared registry")
        assertTrue("using PlayerCall = PlayerRegistry::Call;" in bridge && "return PlayerRegistry::remove(handle);" in bridge)
        assertTrue("return registerPlayer(player);" in bridge, "create does not hand out a registry handle")
        assertTrue("using QualityMpv = PlayerRegistry::QualityMpv<mpv_handle>;" in bridge && "static QualityMpv qualityActiveMpv(jlong handle)" in bridge, "quality calls get a raw mpv handle dispose can free")
        assertTrue("NuvioPlayerRegistry<" !in bridge.replace(registry, ""), "a second registry instance")
    }

    /**
     * Every JNI entry point that names the player type in its body must hold a PlayerCall for its handle,
     * or be create (registerPlayer) or dispose (unregisterPlayer). Entry points without a player handle
     * (window chrome, warmup) never name the player type.
     */
    private fun assertEveryEntryPointUsesPlayerCall(bridge: String, playerType: String, minimum: Int) {
        val entryPoints = Regex("""(?:extern "C" )?JNIEXPORT [^{;]*?((?:Java_|NP\()\w+\)?)\s*\([^{;]*?\)\s*\{(.*?)\n\}""", RegexOption.DOT_MATCHES_ALL)
            .findAll(bridge).map { it.groupValues[1] to it.groupValues[2] }.toList()
        assertTrue(entryPoints.size > minimum, "found ${entryPoints.size} entry points")
        val unresolved = entryPoints.filter { (_, body) ->
            Regex("""\b${playerType}\b""").containsMatchIn(body) && "PlayerCall call(handle);" !in body &&
                "unregisterPlayer(handle)" !in body && "return registerPlayer(player);" !in body
        }.map { it.first }
        assertTrue(unresolved.isEmpty(), "entry points that reach $playerType without PlayerCall: $unresolved")
    }

    private suspend fun disposeWhileReading(file: File, cycle: Int) {
        lateinit var frame: JFrame
        lateinit var host: NativePlayerHost
        lateinit var player: NativePlayerController
        SwingUtilities.invokeAndWait {
            host = NativePlayerHost()
            frame = JFrame("Bridge dispose race $cycle").apply { add(host); setSize(640, 400); isVisible = true }
            player = NativePlayerController(host)
            player.attach(file.toURI().toString(), emptyMap(), true, 0, 0, false, onError = { message -> check(message == null) { "Fixture native load failed" } })
        }
        val running = AtomicBoolean(true)
        var readers = emptyList<Thread>()
        try {
            // A Linux host without a GPU (the build server under Xvfb) plays the fixture as audio only:
            // decoder priority 0 turns off mpv's software fallback. The race needs a playing player,
            // not a decoded frame, so there it waits for playback instead.
            withTimeout(20_000) {
                while (true) {
                    val snapshot = player.snapshot()
                    val playing = !snapshot.isLoading &&
                        (snapshot.videoHeight > 0 || (DesktopHostOs.current == DesktopHostOs.LINUX && snapshot.durationMs > 0))
                    if (playing) break
                    delay(50)
                }
            }
            val handle = player.field<Long>("handle")
            check(handle != 0L)
            val reads = AtomicLong()
            val failures = CopyOnWriteArrayList<Throwable>()
            readers = List(READERS) { index ->
                Thread({
                    try {
                        while (running.get()) {
                            // The calls snapshot() makes with the handle it captured.
                            NativePlayerBridge.isLoading(handle)
                            NativePlayerBridge.isPaused(handle)
                            NativePlayerBridge.positionMs(handle)
                            NativePlayerBridge.durationMs(handle)
                            NativePlayerBridge.stringProperty(handle, "video-out-params/dw")
                            NativePlayerBridge.stringProperty(handle, "video-params/w")
                            NativePlayerBridge.stringProperty(handle, "track-list")
                            NativePlayerBridge.qualityProperty(handle, false, "time-pos")
                            reads.incrementAndGet()
                        }
                    } catch (error: Throwable) {
                        failures += error
                    }
                }, "dispose-race-reader-$cycle-$index").apply { isDaemon = true; start() }
            }
            withTimeout(5_000) { while (reads.get() < 50) delay(5) }
            // The production teardown: the handle is detached and disposed on nuvio-player-dispose.
            SwingUtilities.invokeAndWait { player.dispose() }
            player.field<Thread?>("disposeInFlight")?.join(20_000)
            val afterDispose = reads.get()
            withTimeout(5_000) { while (reads.get() < afterDispose + 200) delay(5) }
            running.set(false)
            readers.forEach { it.join(5_000) }
            assertTrue(failures.isEmpty(), "bridge reads failed: $failures")
            assertEquals("", NativePlayerBridge.stringProperty(handle, "video-params/w"), "a disposed handle reads as empty")
            assertEquals(0L, NativePlayerBridge.positionMs(handle), "a disposed handle has no position")
            assertEquals("", NativePlayerBridge.qualityProperty(handle, false, "time-pos"), "a disposed handle has no quality mpv")
            if (DesktopHostOs.current == DesktopHostOs.MACOS) {
                // Only a bridge that knows the handle is gone refuses this. Unfixed, the freed player
                // either crashed here or still moved its surface when its memory was not reused yet.
                // Linux has no surface reparenting (its entry point is an empty stub).
                var moved = true
                SwingUtilities.invokeAndWait { moved = NativePlayerBridge.reparentSurface(handle, AwtNativeViewResolver.resolveNativeViewPointer(host)) }
                assertTrue(!moved, "a disposed handle still reached its player")
            }
        } finally {
            running.set(false)
            readers.forEach { it.join(5_000) }
            SwingUtilities.invokeAndWait { frame.dispose() }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> NativePlayerController.field(name: String): T =
        javaClass.getDeclaredField(name).apply { isAccessible = true }.get(this) as T

    private companion object {
        const val CYCLES = 4
        const val READERS = 4
    }
}
