package com.nuvio.app.features.player

import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A video whose sound starts at 0:00 must not be heard before it is seen. The opening covers the
 * picture until playback is confirmed and then fades, so on macOS a fresh start is held: mpv waits
 * paused on its first frame and the controls page starts it ("startPlayback") as the opening leaves.
 * Its first sound must not be cut off either: mpv's avfoundation output drops what it is given
 * before it is ready, so the bridge lets the first samples queue before the audio clock starts.
 * What is audible is measured by `scripts/tests/held-start-sound.sh` (stepped tone and microphone).
 */
class HeldStartAudioTest {
    private val js = File("src/desktopMain/resources/player-ui/controls.js").readText()
    private val bridge = File("src/desktopMain/native/macos/player_bridge.mm").readText()

    @Test
    fun thePageStartsAHeldPlaybackOnlyOnceTheOpeningHasFadedOut() {
        val block = js.substringAfter("// Sound and picture start once the opening has faded out").substringBefore("// Until the native view")
        val guard = Regex("""if \(([^)]*)\) \{\s*startPlaybackRequested = true;""").find(block)?.groupValues?.get(1)
        assertTrue(guard != null, "controls.js asks for startPlayback")
        assertTrue("nativeStartHeld" in guard && "!showOpening" in guard && "!state.isLoading" in guard, guard)
        // Sent from a timer that lasts the opening's fade, and dropped if the opening comes back.
        assertTrue(Regex("""setTimeout\(\(\) => \{[^}]*send\("startPlayback"\);\s*\}, fadeMs\)""").containsMatchIn(block), block)
        assertTrue("else if (showOpening && startPlaybackRequested)" in block)
        // The request goes out earlier by the time the audio output needs to become audible.
        assertTrue("Math.max(0, openingFadeMs() - nativeAudioStartLeadMs)" in block, block)
        assertTrue("nativeAudioStartLeadMs = Math.max(0, Number(update.audioStartLeadMs) || 0);" in js)
    }

    /**
     * NUVIO-BUG-57: the wait lasted 180 ms (an old `.opening-overlay` rule) while a later rule faded
     * the opening over 400 ms, so playback started halfway through the fade. The page reads the fade
     * from the computed style; its fallback must equal the rule that wins the cascade.
     */
    @Test
    fun theStartWaitAndTheOpeningsEffectiveFadeAreTheSameNumber() {
        val fade = js.substringAfter("const openingFadeMs = () => {").substringBefore("\n};")
        assertTrue("getComputedStyle(openingOverlay)" in fade && "transitionDuration" in fade, fade)
        assertTrue("return OPENING_FADE_MS;" in fade, fade)
        val fallbackMs = Regex("""const OPENING_FADE_MS = (\d+);""").find(js)?.groupValues?.get(1)?.toInt()
        val css = File("src/desktopMain/resources/player-ui/controls.css").readText()
        // Top-level rules for exactly `.opening-overlay` that set a transition; the last one wins.
        val transitions = Regex("""(?m)^(?=\S)([^{}@/]+)\{([^}]*)\}""").findAll(css)
            .filter { rule -> rule.groupValues[1].split(',').any { it.trim() == ".opening-overlay" } }
            .mapNotNull { rule ->
                Regex("""(?m)^\s*transition\s*:\s*([^;]+);""").find(rule.groupValues[2])?.groupValues?.get(1)?.trim()
            }.toList()
        assertEquals(1, transitions.size, "one .opening-overlay transition, no overridden copies: $transitions")
        val cssMs = Regex("""opacity (\d+)ms""").find(transitions.last())?.groupValues?.get(1)?.toInt()
        assertEquals(cssMs, fallbackMs, "the opening's fade and OPENING_FADE_MS must stay equal: ${transitions.last()}")
        // The opening is hidden (display: none) only after that fade, not partway through it.
        assertTrue("openingOverlay.hidden = true; }, openingFadeMs() + 60)" in js)
    }

    @Test
    fun aHeldFirstFrameReleasesTheOpeningWithoutWaitingForPlaybackToAdvance() {
        val track = js.substringAfter("const trackOpeningPlayback =").substringBefore("\n};")
        assertTrue(Regex("""if \(nativeStartHeld\) \{\s*openingPlaybackConfirmed = true;""").containsMatchIn(track))
    }

    /**
     * NUVIO-BUG-57: Night Mode (a stereo filter) was added while the start was held, but mpv rebuilt
     * its audio output only once sound flowed, 0.75 s into playback: an underrun cut the sound and
     * the picture dropped about 120 frames to catch up. A chain changed during the hold is settled
     * by a paused seek in place, and the start is configured only after that seek.
     */
    @Test
    fun anAudioChainChangedDuringTheHoldIsRebuiltBeforeTheStartIsConfigured() {
        val controller = File("src/desktopMain/kotlin/com/nuvio/app/features/player/desktop/NativePlayerController.kt").readText()
        val mark = controller.substringAfter("private fun markStartConfiguredIfReady(").substringBefore("\n    }\n")
        val settle = mark.indexOf("NativePlayerBridge.seekTo(current, NativePlayerBridge.positionMs(current)")
        assertTrue(settle >= 0, mark)
        assertTrue(Regex("""startAudioChainChangedHandle == current && startAudioSettledHandle != current""").containsMatchIn(mark), mark)
        assertTrue(settle < mark.indexOf("startConfiguredHandle = current"), "the seek comes before the start is configured")
        assertTrue("if (applyNightMode(true)) noteStartAudioChainChanged(current)" in controller)
        assertTrue("if (changed) noteStartAudioChainChanged(current)" in controller)
        // A seek made while held waits for its own first frame again.
        val seek = bridge.substringAfter("- (void)seekToMilliseconds:(long long)positionMs {").substringBefore("\n}")
        assertTrue("if (_startHeld.load()) _startFrameReady.store(false);" in seek, seek)
        // The seek runs on the main queue after the start is marked configured: a release that
        // arrives before its frame waits for that frame instead of starting mid-seek.
        val release = bridge.substringAfter("- (void)releaseStartHold {").substringBefore("\n}")
        assertTrue(Regex("""if \(!_startFrameReady\.load\(\)\) \{[^}]*_startReleaseAfterFrame = YES;\s*return;""").containsMatchIn(release), release)
        assertTrue("if (player && player->_startReleaseAfterFrame) [player releaseStartHold];" in bridge)
    }

    @Test
    fun theBridgeLoadsAFreshStartPausedAndPlaysItOnlyWhenReleased() {
        assertTrue("BOOL holdStart = playWhenReady && !_isStaging;" in bridge)
        assertTrue("if (!holdStart) [self setPaused:!playWhenReady];" in bridge)
        assertTrue(Regex("""isEqualToString:@"startPlayback"\]\) \{\s*\[self releaseStartHold\];""").containsMatchIn(bridge))
        // Ready (not loading) only once mpv has shown the first frame of the held start.
        assertTrue("if (_startHeld.load()) return !fileReady || !_startFrameReady.load() || bufferingCache;" in bridge)
        assertTrue("case MPV_EVENT_PLAYBACK_RESTART:" in bridge)
    }

    @Test
    fun aPlayRequestDoesNotEndTheHoldAndAHeldStartReportsNoProgress() {
        val setPaused = bridge.substringAfter("- (void)setPaused:(BOOL)paused {").substringBefore("\n}")
        assertTrue(Regex("""if \(_startHeld\.load\(\)\) \{[^}]*if \(!paused\) return;""").containsMatchIn(setPaused), setPaused)
        val estimate = bridge.substringAfter("- (double)estimatedPositionSeconds {").substringBefore("\n}")
        assertTrue("if (!_startHeld.load() && !_cachedPaused.load()" in estimate, estimate)
        assertTrue("[HeldStart]" !in bridge, "diagnostic logging left in the bridge")
    }

    /**
     * Night mode and the preferred audio track are applied once the file is ready. After the start
     * that rebuilt the audio a moment into playback: on a 5.1 film 1.6 s of sound was skipped and
     * the picture dropped 48 frames to catch up (owner's QA, 5 Dec 2026).
     */
    @Test
    fun aHeldStartWaitsUnderTheOpeningForTheAppsAudioSetup() {
        assertTrue("kStartConfiguredProperty = \"user-data/nuvio/start-configured\"" in bridge)
        val sync = bridge.substringAfter("BOOL loading = [self rawLoadingWithPaused:paused ended:ended duration:duration];").substringBefore("evaluateJavaScript")
        assertTrue("BOOL startSetupPending = startHeld && !loading && !self->_startConfigured.load()" in sync, sync)
        assertTrue("kStartConfigureTimeoutSeconds" in sync && "loading || startSetupPending ? @\"true\"" in sync, sync)
        val controller = File("src/desktopMain/kotlin/com/nuvio/app/features/player/desktop/NativePlayerController.kt").readText()
        assertTrue("private const val START_CONFIGURED_PROPERTY = \"user-data/nuvio/start-configured\"" in controller)
        val mark = controller.substringAfter("private fun markStartConfiguredIfReady(current: Long)").substringBefore("\n    }")
        assertTrue(mark.indexOf("if (nightModeRestorePending) return") in 0 until mark.indexOf("qualitySet(START_CONFIGURED_PROPERTY, \"yes\")"), mark)
        assertTrue("startAudioPreferenceHandle != current && !waited" in mark, mark)
        assertTrue("if (!isLoading && !nightModeRestored) markStartConfiguredIfReady(current)" in controller)
        val apply = controller.substringAfter("override fun applyAudioLanguagePreferences(").substringBefore("\n    }")
        assertTrue("noteStartAudioPreference()" in apply, apply)
    }

    @Test
    fun theFirstSamplesOfAHeldStartQueueBeforeTheAudioClockStarts() {
        val release = bridge.substringAfter("- (void)releaseStartHold {").substringBefore("\n}")
        val armed = release.indexOf("gAudioStartLeadArmed.store(_aoIsAvfoundation.load());")
        assertTrue(armed >= 0 && armed < release.indexOf("mpv_set_property(_mpv, \"pause\""), release)
        assertTrue("installAudioStartLead();" in bridge.substringBefore("setMpvOptionString(_mpv, \"ao\", \"avfoundation,coreaudio,\");").takeLast(200))
        val lead = bridge.substringAfter("static void installAudioStartLead() {").substringBefore("\nstatic void setMpvOptionString")
        // The clock starts late, and until it has settled mpv is told where the sound really is.
        assertTrue("dispatch_after(dispatch_time(DISPATCH_TIME_NOW, (int64_t)(kAudioStartQueueSeconds * NSEC_PER_SEC))" in lead, lead)
        assertTrue("lead->base + (now - lead->startAt - kAudioStartOutputSeconds)" in lead, lead)
        assertTrue("audioStartLeadMs:%d" in bridge)
    }
}
