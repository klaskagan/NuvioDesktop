package com.nuvio.app.features.trakt

import com.nuvio.app.features.tracking.TrackingRefreshIntent
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.tracking.WatchProgressSource
import com.nuvio.app.features.watchprogress.WatchProgressSourceCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import java.util.concurrent.CountDownLatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** NUVIO-BUG-167: skipping unchanged downloads must not skip a change made on another device. */
class TraktChangeDetectionTest {
    /** A later return to the window: past the few seconds in which callers share one answer. */
    private suspend fun returnToWindow(profileId: Int): Boolean {
        traktActivities.invalidate()
        return WatchProgressSourceCoordinator.refreshActiveSource(profileId = profileId, force = false).succeeded
    }

    private suspend fun browse() {
        traktActivities.invalidate()
        rewind(TraktLibraryRepository, "lastRefreshAtMs", byMs = 61_000)
        rewind(TraktLibraryRepository, "lastCheckedAtMs", byMs = 61_000)
        TraktTrackingLibraryProvider.refresh(TrackingRefreshIntent.AUTOMATIC)
    }

    @Test
    fun `a return to the window asks once and downloads what changed`() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        FakeTraktAccount(profileId = 73).use { trakt ->
            TrackingSettingsRepository.setWatchProgressSource(WatchProgressSource.TRAKT, 73)
            assertTrue(WatchProgressSourceCoordinator.refreshActiveSource(profileId = 73, force = true).succeeded)

            trakt.clear()
            assertTrue(returnToWindow(73))
            assertEquals(1, trakt.checks, "progress and watched history share one check")
            assertEquals(emptyList(), trakt.downloads)

            trakt.watchedAt = "2026-12-02T10:00:00.000Z"
            assertTrue(returnToWindow(73))
            for (path in listOf("/sync/playback/movies", "/sync/history/movies", "/sync/watched/movies", "/sync/watched/shows")) {
                assertEquals(1, trakt.downloads.count { it == path }, "$path in ${trakt.downloads}")
            }

            trakt.clear()
            trakt.droppedAt = "2026-12-02T10:00:00.000Z"
            assertTrue(returnToWindow(73))
            assertTrue("/users/hidden/dropped" in trakt.downloads, "${trakt.downloads}")
            assertFalse("/sync/watched/movies" in trakt.downloads, "dropping a show leaves watched films alone")
        }
    }

    @Test
    fun `a failed check keeps the loaded progress and downloads nothing`() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        FakeTraktAccount(profileId = 74).use { trakt ->
            TrackingSettingsRepository.setWatchProgressSource(WatchProgressSource.TRAKT, 74)
            assertTrue(WatchProgressSourceCoordinator.refreshActiveSource(profileId = 74, force = true).succeeded)

            trakt.clear()
            trakt.activitiesFail = true
            trakt.watchedAt = "2026-12-02T10:00:00.000Z"
            assertFalse(returnToWindow(74), "reported as not refreshed, so the next return tries again")
            assertEquals(emptyList(), trakt.downloads)
            assertTrue(TraktProgressRepository.uiState.value.hasLoadedRemoteProgress)

            trakt.activitiesFail = false
            assertTrue(returnToWindow(74))
            assertTrue("/sync/watched/movies" in trakt.downloads && "/sync/history/movies" in trakt.downloads, "${trakt.downloads}")
        }
    }

    @Test
    fun `progress and library are downloaded again after half an hour without a change`() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        FakeTraktAccount(profileId = 75).use { trakt ->
            TraktTrackingProgressProvider.refresh(force = true, sourceChanged = false)
            TraktTrackingLibraryProvider.refresh(TrackingRefreshIntent.AUTOMATIC)

            trakt.clear()
            rewind(TraktProgressRepository, "lastFullRefreshAtMs", byMs = 31 * 60_000)
            rewind(TraktLibraryRepository, "lastRefreshAtMs", byMs = 31 * 60_000)
            TraktTrackingProgressProvider.refresh(force = false, sourceChanged = false)
            browse()

            assertTrue("/sync/history/movies" in trakt.downloads, "${trakt.downloads}")
            assertTrue("/users/me/watchlist/movies/rank" in trakt.downloads, "${trakt.downloads}")
        }
    }

    @Test
    fun `browsing picks up a watchlist change and ignores watched ones`() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        FakeTraktAccount(profileId = 76).use { trakt ->
            TraktTrackingLibraryProvider.refresh(TrackingRefreshIntent.AUTOMATIC)

            trakt.clear()
            trakt.watchedAt = "2026-12-02T10:00:00.000Z"
            browse()
            assertEquals(1, trakt.checks)
            assertEquals(emptyList(), trakt.downloads)

            trakt.watchlistedAt = "2026-12-02T10:00:00.000Z"
            browse()
            assertTrue("/users/me/watchlist/movies/rank" in trakt.downloads, "${trakt.downloads}")
            assertTrue("/users/me/lists" in trakt.downloads, "the change may be a new list")

            trakt.clear()
            TraktTrackingLibraryProvider.refresh(TrackingRefreshIntent.AUTOMATIC)
            assertEquals(0, trakt.checks, "asked at most once a minute")
        }
    }

    @Test
    fun `a dropped show whose list failed to load is asked for again`() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        FakeTraktAccount(profileId = 77).use { trakt ->
            TraktTrackingProgressProvider.refresh(force = true, sourceChanged = false)
            trakt.droppedAt = "2026-12-02T10:00:00.000Z"
            trakt.droppedShowsFail = true
            traktActivities.invalidate()
            TraktTrackingProgressProvider.refresh(force = false, sourceChanged = false)

            trakt.clear()
            trakt.droppedShowsFail = false
            TraktTrackingProgressProvider.refresh(force = false, sourceChanged = false)
            assertTrue("/users/hidden/dropped" in trakt.downloads, "${trakt.downloads}")

            trakt.clear()
            TraktTrackingProgressProvider.refresh(force = false, sourceChanged = false)
            assertEquals(emptyList(), trakt.downloads)
        }
    }

    @Test
    fun `retry downloads the library even while an automatic check is running`() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        FakeTraktAccount(profileId = 78).use { trakt ->
            TraktTrackingLibraryProvider.refresh(TrackingRefreshIntent.AUTOMATIC)

            trakt.clear()
            val gate = CountDownLatch(1)
            trakt.activitiesGate = gate
            val automatic = launch(Dispatchers.Default) { browse() }
            withTimeout(5_000) { while (trakt.checks == 0) delay(5) }
            val retry = launch(Dispatchers.Default) {
                TraktTrackingLibraryProvider.refresh(TrackingRefreshIntent.USER_INITIATED)
            }
            delay(100)
            gate.countDown()
            automatic.join()
            retry.join()

            assertEquals(1, trakt.downloads.count { it == "/users/me/watchlist/movies/rank" }, "${trakt.downloads}")
        }
    }
}
