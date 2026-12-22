package com.nuvio.app.features.mdblist

import com.nuvio.app.features.trakt.EpisodeMappingEntry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-187: MdbListEpisodeMappingService shares one in-flight lookup per show. When the caller
 * that started it is cancelled, the lookup must still be completed and removed: later callers start
 * a fresh one, and callers already waiting try again. A waiter's own cancellation stays one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MdbListEpisodeMappingCancellationTest {

    /** The first lookup hangs until it is cancelled, the later ones answer. */
    private class Lookups {
        var started = 0
        suspend fun episodes(contentId: String): List<EpisodeMappingEntry> {
            started += 1
            if (started == 1) awaitCancellation()
            return (1..2).flatMap { season -> (1..3).map { EpisodeMappingEntry(season, it, videoId = "$contentId:$season:$it") } }
        }
    }

    private fun service(scope: CoroutineScope, lookups: Lookups) =
        MdbListEpisodeMappingService(scope, addonEpisodes = lookups::episodes, tmdb = MdbListTestTmdbEpisodes(listOf(6)))

    @Test
    fun `a show is mapped again after its lookup was cancelled while the lookup list was busy`() = runTest {
        val service = service(backgroundScope, Lookups())
        val starter = launch { service.resolve("tt1", MdbListProgressProjection.Empty) }
        runCurrent()

        // Another show's lookup holds the list at the moment the starter cleans up.
        service.inFlightMutex.lock()
        starter.cancel()
        runCurrent()
        service.inFlightMutex.unlock()
        starter.join()

        assertNotNull(service.resolve("tt1", MdbListProgressProjection.Empty), "the show stays unmapped after a cancelled lookup")
    }

    @Test
    fun `a caller waiting on a cancelled lookup gets the mapping`() = runTest {
        val service = service(backgroundScope, Lookups())
        val starter = launch { service.resolve("tt1", MdbListProgressProjection.Empty) }
        runCurrent()
        val waiter = async { service.resolve("tt1", MdbListProgressProjection.Empty) }
        runCurrent()

        starter.cancelAndJoin()

        assertNotNull(waiter.await(), "the waiting caller lost the mapping")
    }

    @Test
    fun `a waiting caller that is cancelled itself stays cancelled`() = runTest {
        val lookups = Lookups()
        val service = service(backgroundScope, lookups)
        val starter = launch { service.resolve("tt1", MdbListProgressProjection.Empty) }
        runCurrent()
        val wentOn = CompletableDeferred<Unit>()
        val waiter = launch {
            service.resolve("tt1", MdbListProgressProjection.Empty)
            wentOn.complete(Unit)
        }
        runCurrent()

        waiter.cancelAndJoin()

        assertTrue(waiter.isCancelled)
        assertFalse(wentOn.isCompleted, "a cancelled waiter must not go on as if the lookup had returned")
        assertTrue(lookups.started == 1, "a cancelled waiter must not start a lookup")
        starter.cancelAndJoin()
    }
}
