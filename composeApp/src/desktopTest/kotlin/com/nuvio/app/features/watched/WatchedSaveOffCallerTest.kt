package com.nuvio.app.features.watched

import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.PendingProfileWrites
import com.nuvio.app.core.storage.holdStoreWrites
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tracking.WatchProgressSource
import com.nuvio.app.features.watching.sync.WatchedDeltaEvent
import com.nuvio.app.features.watching.sync.WatchedSyncAdapter
import com.nuvio.app.testing.BlockedNetwork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-145: marking a title watched returns without encoding and writing the whole watched
 * history on the calling thread (a poster, menu or Details mark runs on the UI thread). The mark
 * still reaches the disk. Uses the real desktop WatchedStorage in the isolated test home.
 */
class WatchedSaveOffCallerTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    @BeforeTest
    fun setUp() = BlockedNetwork.install()

    @AfterTest
    fun tearDown() {
        WatchedRepository.clearLocalState()
    }

    private fun item(i: Int) = WatchedItem(
        id = "tt${1_000_000 + i / 40}",
        type = "series",
        name = "Some Show Title ${i / 40}",
        poster = "https://image.example/w500/abcdefghijklmnopqrstuvwx${i / 40}.jpg",
        releaseInfo = "2019",
        season = 1 + (i / 10) % 4,
        episode = 1 + i % 10,
        videoId = "tt${1_000_000 + i / 40}:${1 + (i / 10) % 4}:${1 + i % 10}",
        markedAtEpochMs = 1_700_000_000_000L + i,
    )

    private fun movie(id: String) = WatchedItem(id = id, type = "movie", name = "Movie $id", markedAtEpochMs = 0L)

    @Suppress("UNCHECKED_CAST")
    private fun authState(): MutableStateFlow<AuthState> =
        AuthRepository::class.java.getDeclaredField("_state").apply { isAccessible = true }.get(AuthRepository) as MutableStateFlow<AuthState>

    private fun loadHistory(profileId: Int, count: Int) {
        WatchedStorage.savePayload(
            profileId,
            json.encodeToString(StoredWatchedPayload(items = (0 until count).map(::item), deltaInitialized = true)),
        )
        WatchedRepository.clearLocalState()
        WatchedRepository.onProfileChanged(profileId)
    }

    /** Waits until [thread] ends or stops to wait for a lock; true while it is still waiting. */
    private fun isStillWaiting(thread: Thread): Boolean {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30)
        while (thread.isAlive && thread.state == Thread.State.RUNNABLE) {
            assertTrue(System.nanoTime() < deadline, "${thread.name} neither ended nor waited")
            Thread.sleep(5)
        }
        return thread.isAlive
    }

    private fun waitUntilStored(profileId: Int, id: String) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60)
        while (WatchedStorage.loadPayload(profileId)?.contains("\"$id\"") != true) {
            assertTrue(System.nanoTime() < deadline, "the mark of $id never reached the disk")
            Thread.sleep(20)
        }
    }

    @Test
    fun markWatched_returnsWhileTheStoreIsBusy_andTheMarkIsSavedAfterwards() {
        val profileId = 51
        loadHistory(profileId, 10_000)

        val release = holdStoreWrites("nuvio_watched")
        val returned = CountDownLatch(1)
        val caller = thread(name = "mark-caller") {
            WatchedRepository.markWatchedLocally(listOf(movie("tt9900001")))
            returned.countDown()
        }
        val returnedWhileBusy = try {
            returned.await(10, TimeUnit.SECONDS)
        } finally {
            release()
        }
        caller.join()

        assertTrue(returnedWhileBusy, "marking watched waited for the watched history to be written")
        waitUntilStored(profileId, "tt9900001")
    }

    @Test
    fun signOutClear_writesTheMarkStillOnItsWayFirst() {
        val profileId = 54
        loadHistory(profileId, 200)
        val release = holdStoreWrites("nuvio_watched")
        val marked = CountDownLatch(1)
        val cleared = thread(name = "sign-out") {
            WatchedRepository.markWatchedLocally(listOf(movie("tt9900054")))
            marked.countDown()
            WatchedRepository.clearLocalState()
        }
        try {
            assertTrue(marked.await(10, TimeUnit.SECONDS), "marking watched waited for the store")
            assertTrue(isStillWaiting(cleared), "clearing returned before the pending mark was written")
        } finally {
            release()
        }
        cleared.join()

        // No wait: clearing (sign-out) returns only once the mark is stored, before the wipe runs.
        assertNotNull(WatchedStorage.loadPayload(profileId)).let { stored ->
            assertTrue(stored.contains("\"tt9900054\""), "the mark made before sign-out was not stored")
        }
    }

    @Test
    fun profileSwitch_writesTheMarkStillOnItsWayFirst() {
        val profileId = 55
        loadHistory(profileId, 200)
        val release = holdStoreWrites("nuvio_watched")
        val marked = CountDownLatch(1)
        val switched = thread(name = "profile-switch") {
            WatchedRepository.markWatchedLocally(listOf(movie("tt9900055")))
            marked.countDown()
            WatchedRepository.onProfileChanged(56)
        }
        try {
            assertTrue(marked.await(10, TimeUnit.SECONDS), "marking watched waited for the store")
            assertTrue(isStillWaiting(switched), "the profile switch read the store before the pending mark was written")
        } finally {
            release()
        }
        switched.join()

        assertTrue(
            WatchedStorage.loadPayload(profileId).orEmpty().contains("\"tt9900055\""),
            "the mark made before the profile switch was not stored",
        )
    }

    @Test
    fun signOutWipe_waitsForAWriteInFlight_andNothingLandsAfterIt() {
        val profileId = 57
        loadHistory(profileId, 200)
        val release = holdStoreWrites("nuvio_watched")
        WatchedRepository.markWatchedLocally(listOf(movie("tt9900057")))
        // Stands in for the sign-out wipe of this profile's history (a real wipe would also reset
        // the store objects the other tests hold).
        val wiped = thread(name = "wipe") {
            PendingProfileWrites.discardPendingWhile { DesktopStorage.store("nuvio_watched").remove("watched_$profileId") }
        }
        try {
            assertTrue(isStillWaiting(wiped), "the wipe ran while a save was being written")
        } finally {
            release()
        }
        wiped.join()
        PendingProfileWrites.flushAll()

        assertEquals(null, WatchedStorage.loadPayload(profileId), "a save landed after the wipe")
    }

    /** NUVIO-BUG-186: a mark changes the published list in place of sorting the whole history again. */
    @Test
    fun marksAndUnmarks_publishTheSameAsAFullLoad() {
        val profileId = 58
        loadHistory(profileId, 400)
        val marked = listOf(item(7), item(8), item(399)).map { it.copy(name = "Marked again") } + movie("tt9900058")
        WatchedRepository.markWatchedLocally(marked)
        assertEquals(marked.map { it.id }.toSet(), WatchedRepository.uiState.value.items.take(4).map { it.id }.toSet(), "new marks come first")
        // An alias of the stored type: the item is stored as "series".
        WatchedRepository.unmarkWatchedLocally(listOf(item(20).copy(type = "tv"), item(8)))
        WatchedRepository.updateFullyWatchedSeriesStates(mapOf("series:tt1000001:-1:-1" to true))
        val published = WatchedRepository.uiState.value

        PendingProfileWrites.flushAll()
        WatchedRepository.clearLocalState()
        WatchedRepository.onProfileChanged(profileId)
        val loaded = WatchedRepository.uiState.value

        assertEquals(399, published.items.size)
        assertEquals(loaded.items.toSet(), published.items.toSet())
        assertEquals(loaded.items.map { it.markedAtEpochMs }, published.items.map { it.markedAtEpochMs }, "newest first")
        assertEquals(loaded.watchedKeys, published.watchedKeys)
        assertEquals(published.items.map { watchedItemKey(it.type, it.id, it.season, it.episode) }.toSet(), published.watchedKeys)
    }

    /** A pull stores each page as it comes and publishes after the last: a page can stay unpublished. */
    @Test
    fun aMarkAfterAPullThatFailedHalfway_publishesThePulledPageToo() {
        val profileId = ProfileRepository.activeProfileId
        loadHistory(profileId, 10)
        val originalAdapter = WatchedRepository.syncAdapter
        WatchedRepository.syncAdapter = object : WatchedSyncAdapter {
            override suspend fun pull(profileId: Int, pageSize: Int) = emptyList<WatchedItem>()
            override suspend fun push(profileId: Int, items: Collection<WatchedItem>) = Unit
            override suspend fun delete(profileId: Int, items: Collection<WatchedItem>) = Unit
            override suspend fun pullDelta(profileId: Int, sinceEventId: Long, limit: Int): List<WatchedDeltaEvent> {
                if (sinceEventId > 0L) error("connection lost")
                return (1..limit).map { n ->
                    WatchedDeltaEvent(n.toLong(), "upsert", "tt77$n", "movie", "Pulled $n", null, null, 1_700_000_100_000L + n)
                }
            }
        }
        val auth = authState()
        val originalAuth = auth.value
        auth.value = AuthState.Authenticated(userId = "fixture-user", email = null, isAnonymous = false)
        try {
            val refreshed = runBlocking {
                WatchedRepository.refreshForSource(profileId, WatchProgressSource.NUVIO_SYNC, forceSnapshot = false)
            }
            assertFalse(refreshed, "the second page was meant to fail")
        } finally {
            auth.value = originalAuth
            WatchedRepository.syncAdapter = originalAdapter
        }
        WatchedRepository.markWatchedLocally(listOf(movie("tt9900060")))

        val published = WatchedRepository.uiState.value
        assertTrue(watchedItemKey("movie", "tt771") in published.watchedKeys, "the pulled page is stored but not shown")
        assertTrue(watchedItemKey("movie", "tt9900060") in published.watchedKeys)
    }

    @Test
    fun marksFromSeveralThreads_areAllPublished() {
        val profileId = 59
        loadHistory(profileId, 2_000)
        val start = CountDownLatch(1)
        val threads = (0 until 4).map { t ->
            thread(name = "marker-$t") {
                start.await()
                repeat(50) { n -> WatchedRepository.markWatchedLocally(listOf(movie("tt99$t$n"))) }
            }
        }
        start.countDown()
        threads.forEach(Thread::join)

        val published = WatchedRepository.uiState.value
        assertEquals(2_000 + 4 * 50, published.items.size)
        assertEquals(published.items.map { watchedItemKey(it.type, it.id, it.season, it.episode) }.toSet(), published.watchedKeys)
    }

    @Test
    fun markWatched_callerTimeWithALargeHistory() {
        for ((profileId, count) in listOf(52 to 10_000, 53 to 30_000)) {
            loadHistory(profileId, count)
            // Warm the code path once, then time one mark on the calling thread.
            WatchedRepository.markWatchedLocally(listOf(movie("tt98${profileId}00")))
            waitUntilStored(profileId, "tt98${profileId}00")
            val start = System.nanoTime()
            WatchedRepository.markWatchedLocally(listOf(movie("tt98${profileId}01")))
            val callerMs = (System.nanoTime() - start) / 1_000_000.0
            waitUntilStored(profileId, "tt98${profileId}01")
            val storedChars = WatchedStorage.loadPayload(profileId).orEmpty().length
            println(
                "WatchedSaveOffCallerTest items=$count storedChars=$storedChars " +
                    "callerMs=${"%.1f".format(callerMs)}",
            )
        }
    }
}
