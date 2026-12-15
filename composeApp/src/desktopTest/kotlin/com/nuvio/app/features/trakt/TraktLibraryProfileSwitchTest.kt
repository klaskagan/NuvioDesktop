package com.nuvio.app.features.trakt

import com.nuvio.app.features.addons.RawHttpResponse
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-154: a Trakt library refresh that started for one profile and ends after a switch
 * must not show or save its lists for the profile switched to, and that profile's own refresh
 * must still run.
 */
class TraktLibraryProfileSwitchTest {
    private val profileField = ProfileRepository.javaClass.getDeclaredField("activeProfileIndex")
        .apply { isAccessible = true }
    private val originalProfile = profileField.getInt(ProfileRepository)
    private val originalHeaders = TraktLibraryRepository.refreshHeaders
    private val originalGet = TraktLibraryRepository.getRequest
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun restore() {
        scope.cancel()
        TraktLibraryRepository.refreshHeaders = originalHeaders
        TraktLibraryRepository.getRequest = originalGet
        for (profile in listOf(PROFILE_A, PROFILE_B)) {
            profileField.setInt(ProfileRepository, profile)
            TraktLibraryRepository.clearLocalState()
        }
        profileField.setInt(ProfileRepository, originalProfile)
        TraktLibraryRepository.onProfileChanged()
    }

    @Test
    fun refreshEndingAfterProfileSwitchKeepsItsListsOutOfTheNewProfile() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        for (profile in listOf(PROFILE_A, PROFILE_B)) {
            profileField.setInt(ProfileRepository, profile)
            TraktLibraryRepository.clearLocalState()
        }

        val releaseA = CompletableDeferred<Unit>()
        val aWatchlistRequested = CompletableDeferred<Unit>()
        TraktLibraryRepository.refreshHeaders = {
            mapOf("Authorization" to "Bearer profile-${ProfileRepository.activeProfileId}")
        }
        TraktLibraryRepository.getRequest = { url, headers ->
            val isA = headers["Authorization"] == "Bearer profile-$PROFILE_A"
            when {
                "/users/me/watchlist/movies" in url && "page=1&" in url -> {
                    if (isA) {
                        aWatchlistRequested.complete(Unit)
                        releaseA.await()
                    }
                    ok(watchlistMovie(if (isA) "tt0000001" else "tt0000002", if (isA) "A movie" else "B movie"))
                }
                else -> ok("[]")
            }
        }

        profileField.setInt(ProfileRepository, PROFILE_A)
        TraktLibraryRepository.onProfileChanged()
        val aRefresh = scope.launch { TraktLibraryRepository.ensureFresh() }
        withTimeout(10_000) { aWatchlistRequested.await() }

        profileField.setInt(ProfileRepository, PROFILE_B)
        TraktLibraryRepository.onProfileChanged()
        val bRefresh = scope.launch { TraktLibraryRepository.ensureFresh() }
        releaseA.complete(Unit)
        withTimeout(10_000) {
            aRefresh.join()
            bRefresh.join()
        }

        val shownIds = TraktLibraryRepository.uiState.value.allItems.map { it.id }
        assertFalse("tt0000001" in shownIds, "profile A's watchlist shown in profile B: $shownIds")
        assertEquals(listOf("tt0000002"), shownIds, "profile B's own refresh did not run")

        val savedForB = TraktLibraryStorage.loadPayload().orEmpty()
        assertFalse("tt0000001" in savedForB, "profile A's lists saved under profile B")
        assertTrue("tt0000002" in savedForB, "profile B's lists were not saved")
    }

    /**
     * A profile switch sets the active profile before the repositories hear about it. A refresh that
     * ends in that gap is not cancelled, and must still keep its lists out of the new profile.
     */
    @Test
    fun refreshEndingBeforeTheSwitchReachesTheRepositoryWritesNothingForTheNewProfile() = runBlocking {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        for (profile in listOf(PROFILE_A, PROFILE_B)) {
            profileField.setInt(ProfileRepository, profile)
            TraktLibraryRepository.clearLocalState()
        }

        val releaseA = CompletableDeferred<Unit>()
        val aWatchlistRequested = CompletableDeferred<Unit>()
        TraktLibraryRepository.refreshHeaders = { mapOf("Authorization" to "Bearer profile-$PROFILE_A") }
        TraktLibraryRepository.getRequest = { url, _ ->
            if ("/users/me/watchlist/movies" in url && "page=1&" in url) {
                aWatchlistRequested.complete(Unit)
                releaseA.await()
                ok(watchlistMovie("tt0000001", "A movie"))
            } else {
                ok("[]")
            }
        }

        profileField.setInt(ProfileRepository, PROFILE_A)
        TraktLibraryRepository.onProfileChanged()
        val aRefresh = scope.launch { TraktLibraryRepository.ensureFresh() }
        withTimeout(10_000) { aWatchlistRequested.await() }

        profileField.setInt(ProfileRepository, PROFILE_B)
        releaseA.complete(Unit)
        withTimeout(10_000) { aRefresh.join() }

        val shownIds = TraktLibraryRepository.uiState.value.allItems.map { it.id }
        assertFalse("tt0000001" in shownIds, "profile A's watchlist shown after the switch: $shownIds")
        assertFalse(
            "tt0000001" in TraktLibraryStorage.loadPayload().orEmpty(),
            "profile A's lists saved under profile B",
        )
        TraktLibraryRepository.onProfileChanged()
        assertFalse("tt0000001" in TraktLibraryRepository.uiState.value.allItems.map { it.id })
    }

    private fun ok(body: String) = RawHttpResponse(
        status = 200,
        statusText = "OK",
        url = "",
        body = body,
        headers = mapOf("x-pagination-page-count" to "1"),
    )

    private fun watchlistMovie(imdb: String, title: String) =
        """[{"rank":1,"id":1,"listed_at":"2026-01-01T00:00:00.000Z","type":"movie",""" +
            """"movie":{"title":"$title","year":2020,"ids":{"trakt":${imdb.takeLast(1)},"imdb":"$imdb"}}}]"""

    private companion object {
        const val PROFILE_A = 61
        const val PROFILE_B = 62
    }
}
