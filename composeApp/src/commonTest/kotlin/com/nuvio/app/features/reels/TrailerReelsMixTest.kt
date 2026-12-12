package com.nuvio.app.features.reels

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** Trailer reels' daily mix (Home design "Reel · playing"), with fixed seeds and fake sources. */
class TrailerReelsMixTest {
    private fun films(source: ReelSource, from: Int, count: Int, genres: List<Int> = listOf(18)) =
        (from until from + count).map { ReelCandidate(it, "Film $it", source, genreIds = genres) }

    private val sources = mapOf(
        ReelSource.New to films(ReelSource.New, 100, 20, listOf(28)),
        ReelSource.BecauseYouWatched to films(ReelSource.BecauseYouWatched, 200, 20, listOf(878)),
        ReelSource.YourLists to films(ReelSource.YourLists, 300, 20, listOf(35)),
        ReelSource.Wildcard to films(ReelSource.Wildcard, 400, 20, listOf(99)),
    )

    @Test
    fun everyBlockOfTenBlendsFourNewThreeBecauseTwoListsAndOneWildcard() {
        val feed = buildReelsMix(sources, ReelsExclusions(), seed = 7L, limit = 30)
        assertEquals(30, feed.size)
        feed.chunked(10).forEach { block ->
            val bySource = block.groupingBy { it.source }.eachCount()
            assertEquals(4, bySource[ReelSource.New])
            assertEquals(3, bySource[ReelSource.BecauseYouWatched])
            assertEquals(2, bySource[ReelSource.YourLists])
            assertEquals(1, bySource[ReelSource.Wildcard])
        }
        assertEquals(feed.size, feed.map { it.tmdbId }.toSet().size, "A film appears once")
    }

    @Test
    fun theSameSeedGivesTheSameFeedAndANewDayADifferentOne() {
        val today = reelsDailySeed("2026-12-12", profileId = 1)
        assertEquals(buildReelsMix(sources, ReelsExclusions(), today), buildReelsMix(sources, ReelsExclusions(), today))
        assertEquals(today, reelsDailySeed("2026-12-12", profileId = 1))
        val tomorrow = reelsDailySeed("2026-12-13", profileId = 1)
        assertNotEquals(today, tomorrow)
        assertNotEquals(reelsDailySeed("2026-12-12", profileId = 2), today, "Each profile has its own order")
        assertNotEquals(buildReelsMix(sources, ReelsExclusions(), today), buildReelsMix(sources, ReelsExclusions(), tomorrow))
    }

    @Test
    fun watchedNotInterestedAndSeenTrailersNeverComeBack() {
        val exclusions = ReelsExclusions(
            watchedTmdbIds = setOf(100, 201),
            notInterestedTmdbIds = setOf(300),
            seenTrailers = mapOf(101 to "old-key", 102 to "seen-key"),
        )
        val withKeys = sources + (ReelSource.New to sources.getValue(ReelSource.New).map {
            when (it.tmdbId) {
                101 -> it.copy(trailerKey = "new-key") // a new trailer for a film seen before plays
                102 -> it.copy(trailerKey = "seen-key")
                else -> it
            }
        })
        val ids = buildReelsMix(withKeys, exclusions, seed = 3L, limit = 80).map { it.tmdbId }.toSet()
        assertFalse(100 in ids, "watched")
        assertFalse(201 in ids, "watched")
        assertFalse(300 in ids, "not interested")
        assertFalse(102 in ids, "its trailer was seen as a reel")
        assertTrue(101 in ids, "a film whose newer trailer wasn't seen still plays")
        // A film without a known trailer that was seen is skipped too (its trailer is the one seen).
        assertTrue(exclusions.excludes(ReelCandidate(101, "x", ReelSource.YourLists)))
    }

    @Test
    fun notInterestedCountsAgainstSimilarTitles() {
        val mixed = mapOf(
            ReelSource.New to films(ReelSource.New, 1, 5, listOf(27, 53)) + films(ReelSource.New, 10, 5, listOf(16)),
        )
        val exclusions = ReelsExclusions(notInterestedGenres = mapOf(27 to 2, 53 to 1))
        // Only five places: the horror thrillers lose them to everything else from the same source.
        val feed = buildReelsMix(mixed, exclusions, seed = 11L, limit = 5)
        assertEquals(setOf(10, 11, 12, 13, 14), feed.map { it.tmdbId }.toSet())
        assertEquals(0, exclusions.dislike(ReelCandidate(10, "x", ReelSource.New, genreIds = listOf(16))))
        assertEquals(3, exclusions.dislike(ReelCandidate(1, "x", ReelSource.New, genreIds = listOf(27, 53))))
    }

    @Test
    fun theWildcardStaysOutsideTheUsualGenres() {
        val usual = usualGenres(listOf(listOf(18, 80), listOf(18), listOf(80, 53), listOf(18)))
        assertEquals(setOf(18, 80, 53), usual)
        val wild = mapOf(ReelSource.Wildcard to films(ReelSource.Wildcard, 1, 3, listOf(18)) + films(ReelSource.Wildcard, 10, 3, listOf(99)))
        val feed = buildReelsMix(wild, ReelsExclusions(), seed = 5L, usual = usual)
        assertEquals(setOf(10, 11, 12), feed.map { it.tmdbId }.toSet())
    }

    @Test
    fun aSourceThatRunsOutLeavesItsPlacesToTheOthers() {
        val thin = sources + (ReelSource.New to films(ReelSource.New, 100, 1))
        val block = buildReelsMix(thin, ReelsExclusions(), seed = 1L, limit = 10)
        assertEquals(10, block.size)
        assertEquals(1, block.count { it.source == ReelSource.New })
    }

    @Test
    fun newTrailersAreFromTheLastTwoWeeks() {
        assertTrue(isRecentTrailer("2026-12-01T16:00:00.000Z", "2026-12-12"))
        assertTrue(isRecentTrailer("2026-11-28T00:00:00.000Z", "2026-12-12"))
        assertFalse(isRecentTrailer("2026-11-27T23:00:00.000Z", "2026-12-12"))
        assertFalse(isRecentTrailer("2026-12-13T00:00:00.000Z", "2026-12-12"), "not in the future")
        assertFalse(isRecentTrailer(null, "2026-12-12"))
    }

    @Test
    fun moreLikeThisGoesInAfterTheNextReelWithoutRepeats() {
        val feed = films(ReelSource.New, 1, 6)
        val more = listOf(
            ReelCandidate(3, "dup", ReelSource.MoreLikeThis),
            ReelCandidate(50, "watched", ReelSource.MoreLikeThis),
            ReelCandidate(51, "A", ReelSource.MoreLikeThis),
            ReelCandidate(52, "B", ReelSource.MoreLikeThis),
            ReelCandidate(53, "C", ReelSource.MoreLikeThis),
        )
        val updated = insertMoreLikeThis(feed, position = 1, more = more, exclusions = ReelsExclusions(watchedTmdbIds = setOf(50)))
        assertEquals(listOf(1, 2, 3, 51, 52, 4, 5, 6), updated.map { it.tmdbId })
    }

    @Test
    fun oneWheelGestureMovesExactlyOneReel() {
        val wheel = ReelWheelGesture()
        var moves = 0
        // A trackpad flick: many small events, then momentum, no long pause.
        var t = 0L
        repeat(40) {
            val result = wheel.onScroll(Offset(0f, 0.2f), t)
            assertTrue(result.consumes)
            moves += result.move
            t += 16
        }
        assertEquals(1, moves)
        // After a pause the next gesture moves again, up this time.
        t += 400
        repeat(5) { moves += wheel.onScroll(Offset(0f, -1f), t).move; t += 16 }
        assertEquals(0, moves)
        // A new finger contact during momentum starts a new gesture.
        wheel.onContactBegan()
        assertEquals(1, wheel.onScroll(Offset(0f, 1f), t).move)
    }

    @Test
    fun aSidewaysGestureIsLeftToBack() {
        val wheel = ReelWheelGesture()
        var t = 0L
        repeat(10) {
            val result = wheel.onScroll(Offset(0.4f, 0.05f), t)
            assertEquals(0, result.move)
            assertFalse(result.consumes)
            t += 16
        }
    }

    @Test
    fun theLayeredMoveAndItsPlainFallback() {
        val d = 528f
        // Layered, 40 % in: the leaving video is up, faded and at 96 %, the next rises from its peek.
        val leaving = reelVideoLayer(-0.4f, d, ReelTransitionStyle.Layered)
        assertEquals(-0.4f * d, leaving.translationY)
        assertEquals(0.36f, leaving.alpha, 0.01f)
        assertEquals(0.96f, leaving.scale, 0.001f)
        assertEquals(ReelPeekAlpha, reelVideoLayer(1f, d, ReelTransitionStyle.Layered).alpha, 0.001f)
        // The rail moves at 0.6 × and crossfades; at rest only the current rail shows.
        assertEquals(-0.4f * d * 0.6f, reelRailLayer(-0.4f, d, ReelTransitionStyle.Layered).translationY, 0.01f)
        assertEquals(0f, reelRailLayer(1f, d, ReelTransitionStyle.Layered).alpha)
        assertEquals(1f, reelRailLayer(0f, d, ReelTransitionStyle.Layered).alpha)
        // Plain: both reels move together at full size, the leaving one at full opacity.
        val plain = reelVideoLayer(-0.4f, d, ReelTransitionStyle.PlainSlide)
        assertEquals(ReelLayer(-0.4f * d, 1f, 1f), plain)
        assertEquals(reelVideoLayer(0.6f, d, ReelTransitionStyle.PlainSlide).translationY, 0.6f * d)
        assertEquals(1f, reelRailLayer(0.6f, d, ReelTransitionStyle.PlainSlide).alpha)
    }

    @Test
    fun theNuvioReelsLinkOpensTheFeed() {
        assertEquals(
            com.nuvio.app.core.deeplink.AppDeepLink.TrailerReels,
            com.nuvio.app.core.deeplink.parseAppDeepLink("nuvio://reels"),
        )
    }

    @Test
    fun aTmdbAverageIsNeverLabelledImdb() {
        val candidate = ReelCandidate(1, "Reel", ReelSource.New, voteAverage = 7.4)
        val preview = PreparedReel(candidate, emptyList()).preview()
        assertEquals(null, preview.imdbRating, "No IMDb rating is known, so none is shown")
        assertEquals(listOf("tmdb" to 74.0), preview.externalRatings.map { it.source to it.value }, "TMDB's score shows with its own label")
    }

    @Test
    fun playersStayWithTheSettledReelAndItsNeighbours() {
        assertEquals(listOf(0, 1), reelSlotWindow(0, 8))
        assertEquals(listOf(3, 4, 2), reelSlotWindow(3, 8))
        assertEquals(listOf(7, 6), reelSlotWindow(7, 8))
        assertEquals(listOf(7), reelSlotWindow(8, 8), "At the end card only the last reel keeps its player")
        assertTrue(reelSlotWindow(4, 8).size <= ReelMaxDecoders)
    }
}
