package com.nuvio.app.features.player.skip

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AutoSkipSegmentTypeTest {
    @Test
    fun mapsSupportedIntervalAliases() {
        assertEquals(AutoSkipSegmentType.INTRO, AutoSkipSegmentType.fromSkipIntervalType("opening"))
        assertEquals(AutoSkipSegmentType.INTRO, AutoSkipSegmentType.fromSkipIntervalType("mixed-op"))
        assertEquals(AutoSkipSegmentType.RECAP, AutoSkipSegmentType.fromSkipIntervalType("recap"))
        assertEquals(AutoSkipSegmentType.OUTRO, AutoSkipSegmentType.fromSkipIntervalType("ending"))
        assertEquals(AutoSkipSegmentType.OUTRO, AutoSkipSegmentType.fromSkipIntervalType("credits"))
        assertNull(AutoSkipSegmentType.fromSkipIntervalType("preview"))
    }

    @Test
    fun intervalKeyDistinguishesProviderTypeAndBounds() {
        val interval = SkipInterval(
            startTime = 12.5,
            endTime = 96.0,
            type = "intro",
            provider = "introdb",
        )

        assertEquals("introdb:intro:12.5:96.0", interval.autoSkipKey())
    }

    @Test
    fun resumedPlaybackConsumesOnlyIntervalsAlreadyPassed() {
        val intro = SkipInterval(0.0, 90.0, "intro", "introdb")
        val outro = SkipInterval(1_200.0, 1_260.0, "outro", "introdb")

        val completed = listOf(intro, outro).autoSkipKeysCompletedBy(positionMs = 600_000L)

        assertEquals(setOf(intro.autoSkipKey()), completed)
    }

    @Test
    fun freshPlaybackDoesNotPreconsumeIntervals() {
        val intro = SkipInterval(0.0, 90.0, "intro", "introdb")

        assertTrue(listOf(intro).autoSkipKeysCompletedBy(positionMs = 0L).isEmpty())
    }
    @Test
    fun movieCreditsSkipToThePostCreditsSceneWithoutSkippingTheScene() {
        val credits = SkipInterval(900.0, 960.0, "movie-credits", "introdb")
        val scene = SkipInterval(970.0, 1_000.0, "post-credits", "introdb")
        val intervals = listOf(credits, scene)

        assertTrue(credits.shouldAutoSkip(setOf(AutoSkipSegmentType.MOVIE_CREDITS)))
        assertFalse(credits.shouldAutoSkip(setOf(AutoSkipSegmentType.OUTRO)))
        assertEquals(InternalSkipAction(970_000L, true), credits.internalSkipAction(intervals, 1_020_000L))
        assertNull(scene.internalSkipAction(intervals, 1_020_000L))
        assertFalse(scene.shouldAutoSkip(AutoSkipSegmentType.entries.toSet()))
    }

    @Test
    fun seekingBackIntoCreditsConsumesTheIntervalForAutoSkip() {
        val credits = SkipInterval(900.0, 960.0, "movie-credits", "introdb")
        val scene = SkipInterval(970.0, 1_000.0, "post-credits", "introdb")

        assertEquals(listOf(credits), listOf(credits, scene).intervalsAtSeekPositions(980_000L, 930_000L))
        assertTrue(listOf(credits, scene).intervalsAtSeekPositions(980_000L, 990_000L).isEmpty())
    }

    @Test
    fun recapThatRunsIntoTheIntroIsOneLandingPastBoth() {
        // WandaVision S1 E3: the recap ends at 0:38, the intro runs from 0:41 to 1:05.
        val recap = SkipInterval(0.0, 38.0, "recap", "introdb")
        val intro = SkipInterval(41.0, 65.0, "intro", "introdb")
        val outro = SkipInterval(1_500.0, 1_800.0, "outro", "introdb")
        val intervals = listOf(intro, outro, recap)
        val all = AutoSkipSegmentType.entries.toSet()

        assertEquals(
            AutoSkipLanding(65_000L, listOf(recap, intro)),
            intervals.openingAutoSkipLanding(positionMs = 0L, selectedTypes = all),
        )
        // After the recap's own skip to 0:38, the chain carries on through the intro.
        assertEquals(
            AutoSkipLanding(65_000L, listOf(intro)),
            intervals.openingAutoSkipLanding(38_000L, all, skippedKeys = setOf(recap.autoSkipKey())),
        )
        assertEquals(
            AutoSkipLanding(38_000L, listOf(recap)),
            intervals.openingAutoSkipLanding(0L, setOf(AutoSkipSegmentType.RECAP)),
        )
    }

    @Test
    fun startFromZeroReachesASegmentMarkedAfterTheStudioLogo() {
        // From S1 E2: a logo until 0:07, the recap to 1:05, the intro only at 2:40.
        val recap = SkipInterval(7.0, 65.0, "recap", "introdb")
        val intro = SkipInterval(160.161, 202.752, "intro", "introdb")
        val intervals = listOf(intro, recap)
        val all = AutoSkipSegmentType.entries.toSet()

        assertEquals(AutoSkipLanding(65_000L, listOf(recap)), intervals.openingAutoSkipLanding(0L, all))
        // A resume keeps the tighter reach: 0:01 is 6 s before the recap.
        assertNull(intervals.openingAutoSkipLanding(1_000L, all))
        // Later than 10 s is a scene, not a logo.
        assertNull(listOf(SkipInterval(11.0, 65.0, "recap", "introdb")).openingAutoSkipLanding(0L, all))
    }

    @Test
    fun openingLandingLeavesDistantAndEndSegmentsAlone() {
        val recap = SkipInterval(0.0, 38.0, "recap", "introdb")
        val lateIntro = SkipInterval(120.0, 180.0, "intro", "introdb")
        val outro = SkipInterval(1_500.0, 1_800.0, "outro", "introdb")
        val all = AutoSkipSegmentType.entries.toSet()

        // The intro after a cold open is not in reach of the recap: it keeps its own skip.
        assertEquals(
            AutoSkipLanding(38_000L, listOf(recap)),
            listOf(recap, lateIntro, outro).openingAutoSkipLanding(0L, all),
        )
        assertNull(listOf(lateIntro, outro).openingAutoSkipLanding(0L, all))
        // A resume inside the credits never starts past them.
        assertNull(listOf(outro).openingAutoSkipLanding(1_600_000L, all))
        // A resume past the opening has nothing to skip.
        assertNull(listOf(recap).openingAutoSkipLanding(40_000L, all))
        assertNull(listOf(recap).openingAutoSkipLanding(0L, emptySet()))
    }

    @Test
    fun aSegmentAboutToBeAutoSkippedNeverShowsItsSkipButton() {
        val recap = SkipInterval(0.0, 102.0, "recap", "introdb")
        val intro = SkipInterval(652.0, 666.0, "intro", "introdb")
        val selected = setOf(AutoSkipSegmentType.RECAP, AutoSkipSegmentType.INTRO)
        fun pending(
            interval: SkipInterval,
            types: Set<AutoSkipSegmentType> = selected,
            enabled: Boolean = true,
            skipped: Set<SkipInterval> = emptySet(),
            keys: Set<String> = emptySet(),
        ) = interval.autoSkipPending(enabled, types, skipped, keys)

        // Before the jump (0:00, held start, still loading): pending, so no button.
        assertTrue(pending(recap))
        assertTrue(recap.hidesSkipPrompt(pending(recap), landing = emptySet()))
        // While the seek is in flight its old positions still fall in the recap: still hidden.
        val skippedKeys = setOf(recap.autoSkipKey())
        assertFalse(pending(recap, keys = skippedKeys))
        assertTrue(recap.hidesSkipPrompt(pending(recap, keys = skippedKeys), landing = setOf(recap)))
        // Seeking back into the skipped recap later shows the button again.
        assertFalse(recap.hidesSkipPrompt(pending(recap, keys = skippedKeys), landing = emptySet()))
        // A segment the user seeked into is not auto-skipped, so it shows its button.
        assertFalse(pending(intro, skipped = setOf(intro)))
        // A type that is not auto-skipped, or auto-skip off or held by a watch party: button shows.
        assertFalse(pending(intro, types = setOf(AutoSkipSegmentType.RECAP)))
        assertFalse(pending(intro, enabled = false))
        assertFalse(intro.hidesSkipPrompt(pending(intro, enabled = false), landing = emptySet()))
    }

    @Test
    fun aStartMovedPastTheIntroHidesItsButtonUntilTheFirstSeekLands() {
        // WandaVision S1 E9 from 0:00: the start moves to the intro's end (85 s) and the intro
        // counts as done, but playback sits at 0:00 inside it until the engine has loaded.
        val intro = SkipInterval(0.0, 85.0, "intro", "introdb")
        val later = SkipInterval(2_700.0, 2_760.0, "outro", "introdb")
        val done = setOf(intro.autoSkipKey())
        val pending = intro.autoSkipPending(true, setOf(AutoSkipSegmentType.INTRO), emptySet(), done)
        assertFalse(pending)
        assertTrue(intro.hidesSkipPrompt(pending, landing = emptySet(), startSeekPendingToMs = 85_000L))
        // Once the seek has landed nothing is pending, and seeking back into the intro shows it.
        assertFalse(intro.hidesSkipPrompt(pending, landing = emptySet(), startSeekPendingToMs = 0L))
        // A segment after the start position is not covered by the pending seek.
        assertFalse(later.hidesSkipPrompt(false, landing = emptySet(), startSeekPendingToMs = 85_000L))
    }

    @Test
    fun aStartLandingAMillisecondShortOfTheIntroEndShowsNoButton() {
        // Seen live on WandaVision S1 E9: start moved to 82.000 s, the player reported 81.999 s.
        val intro = SkipInterval(48.0, 82.0, "intro", "introdb")
        val done = setOf(intro.autoSkipKey())
        assertTrue(intro.hidesSkipPrompt(false, emptySet(), positionMs = 81_999L, skippedKeys = done))
        // Seeking back well into the skipped intro shows the button again.
        assertFalse(intro.hidesSkipPrompt(false, emptySet(), positionMs = 60_000L, skippedKeys = done))
        // An intro that was never skipped keeps its button to the end.
        assertFalse(intro.hidesSkipPrompt(false, emptySet(), positionMs = 81_999L, skippedKeys = emptySet()))
    }
}
