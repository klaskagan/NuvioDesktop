package com.nuvio.app.features.trakt

import com.nuvio.app.features.tracking.TrackingRefreshIntent
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.tracking.WatchProgressSource
import com.nuvio.app.features.watchprogress.WatchProgressSourceCoordinator
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-167: each return to the window downloaded the Trakt progress and watched lists again,
 * and Details opens and poster hovers downloaded the whole library again about once a minute.
 * Counts what the app's own HTTP client would send.
 */
class TraktRepeatedDownloadTest {
    @Test
    fun `returning to the window downloads nothing when trakt has nothing new`() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        FakeTraktAccount(profileId = 71).use { trakt ->
            TrackingSettingsRepository.setWatchProgressSource(WatchProgressSource.TRAKT, 71)
            // The full sync at app start, then what SyncManager runs for each return to the window.
            val started = WatchProgressSourceCoordinator.refreshActiveSource(profileId = 71, force = true)
            assertTrue(started.succeeded && started.effectiveSource == WatchProgressSource.TRAKT, "$started")
            assertTrue("/sync/watched/movies" in trakt.downloads && "/sync/history/movies" in trakt.downloads, "${trakt.downloads}")

            trakt.clear()
            repeat(3) {
                assertTrue(WatchProgressSourceCoordinator.refreshActiveSource(profileId = 71, force = false).succeeded)
            }

            assertEquals(emptyList(), trakt.downloads)
        }
    }

    @Test
    fun `browsing downloads the library once while trakt has nothing new`() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        FakeTraktAccount(profileId = 72).use { trakt ->
            // Every Details open and poster hover asks for this refresh.
            TraktTrackingLibraryProvider.refresh(TrackingRefreshIntent.AUTOMATIC)
            assertTrue("/users/me/watchlist/movies/rank" in trakt.downloads, "${trakt.downloads}")

            trakt.clear()
            repeat(3) {
                rewind(TraktLibraryRepository, "lastRefreshAtMs", byMs = 61_000)
                TraktTrackingLibraryProvider.refresh(TrackingRefreshIntent.AUTOMATIC)
            }

            assertEquals(emptyList(), trakt.downloads)
        }
    }
}
