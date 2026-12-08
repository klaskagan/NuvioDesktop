package com.nuvio.app.features.player.skip

import com.nuvio.app.features.player.sleepTimerEpisodeEndMs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerNextEpisodeRulesTest {

    // VisionQuest S1 E1 as IntroDB marks it (outro 2921-3201 s, no post-credits interval), in a
    // 3265 s file: the minute after the outro is a post-credits tail ("Skip to post credits").
    private val visionQuestDurationMs = 3_265_000L
    private val visionQuestOutro = SkipInterval(2_921.0, 3_201.0, "outro", "introdb")

    private fun showsCard(
        positionMs: Long,
        intervals: List<SkipInterval>,
        durationMs: Long = visionQuestDurationMs,
        mode: NextEpisodeThresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
        percent: Float = 99f,
        minutes: Float = 2f,
    ) = PlayerNextEpisodeRules.shouldShowNextEpisodeCard(positionMs, durationMs, intervals, mode, percent, minutes)

    private fun autoPlays(
        positionMs: Long,
        intervals: List<SkipInterval>,
        durationMs: Long = visionQuestDurationMs,
        mode: NextEpisodeThresholdMode = NextEpisodeThresholdMode.PERCENTAGE,
        percent: Float = 99f,
        minutes: Float = 2f,
    ) = PlayerNextEpisodeRules.shouldAutoPlayNextEpisode(positionMs, durationMs, intervals, mode, percent, minutes)

    @Test
    fun visionQuestShowsUpNextWhenTheCreditsStartNotAtTheEndOfTheFile() {
        val intervals = listOf(visionQuestOutro)
        // The Skip button over these credits reads "Skip to post credits".
        assertEquals(true, visionQuestOutro.internalSkipAction(intervals, visionQuestDurationMs)?.skipsToPostCredits)

        assertFalse(showsCard(2_920_000L, intervals))
        assertTrue(showsCard(2_921_000L, intervals))
        assertTrue(showsCard(3_100_000L, intervals))
        for (mode in NextEpisodeThresholdMode.entries) {
            assertTrue(showsCard(2_921_000L, intervals, mode = mode), "mode=$mode")
        }
        // Autoplay keeps its old point, near the end of the tail, not at the credits.
        assertFalse(autoPlays(3_100_000L, intervals))
        assertTrue(autoPlays(3_233_000L, intervals))
    }

    @Test
    fun upNextShowsWithTheCreditsButAutoplayWaitsForAMarkedPostCreditsScene() {
        val outro = SkipInterval(2_921.0, 3_150.0, "outro", "introdb")
        val scene = SkipInterval(3_150.0, 3_240.0, "post-credits", "introdb")
        val intervals = listOf(outro, scene)

        assertFalse(showsCard(2_900_000L, intervals))
        assertTrue(showsCard(2_921_000L, intervals))
        assertTrue(showsCard(3_200_000L, intervals))

        assertFalse(autoPlays(2_921_000L, intervals))
        assertFalse(autoPlays(3_239_000L, intervals))
        assertTrue(autoPlays(3_240_000L, intervals))

        // Sleep timer "End of this episode" still stops at the end of the scene, not the credits.
        val end = sleepTimerEpisodeEndMs(visionQuestDurationMs, hasNextEpisode = true) { autoPlays(it, intervals) }
        assertTrue(end != null && end >= 3_240_000L && end - 3_240_000L <= 500L, "end=$end")
    }

    @Test
    fun anEarlierUserThresholdBringsTheCardUpBeforeTheCredits() {
        val outro = SkipInterval(3_200.0, 3_230.0, "outro", "introdb")
        val intervals = listOf(outro, SkipInterval(3_230.0, 3_260.0, "post-credits", "introdb"))
        val minutes = NextEpisodeThresholdMode.MINUTES_BEFORE_END
        // 3.5 minutes before the end is 3055 s, before the credits at 3200 s.
        assertFalse(showsCard(3_054_000L, intervals, mode = minutes, minutes = 3.5f))
        assertTrue(showsCard(3_055_000L, intervals, mode = minutes, minutes = 3.5f))
        assertFalse(autoPlays(3_100_000L, intervals, mode = minutes, minutes = 3.5f))
    }

    @Test
    fun withoutAPostCreditsSceneTheCardAndAutoplayKeepOnePoint() {
        // Outro running to the end of the file: both at the outro start, as before.
        val toTheEnd = listOf(SkipInterval(3_100.0, 3_263.0, "outro", "introdb"))
        assertFalse(showsCard(3_099_000L, toTheEnd))
        assertTrue(showsCard(3_100_000L, toTheEnd))
        assertTrue(autoPlays(3_100_000L, toTheEnd))

        // No outro data: the user's threshold (99 %) for both.
        val none = emptyList<SkipInterval>()
        for (position in listOf(3_000_000L, 3_232_000L, 3_233_000L, 3_264_000L)) {
            assertEquals(autoPlays(position, none), showsCard(position, none), "position=$position")
        }
        assertFalse(showsCard(3_000_000L, none))
        assertTrue(showsCard(3_233_000L, none))
    }
}
