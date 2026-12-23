package com.nuvio.app.features.watched

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.PendingProfileWrites
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.io.path.readText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-144: a stored watched history of any size loads in full, is never deleted on load, and a
 * stored value that does not fully decode still loads what it can and is kept. Uses the real desktop
 * WatchedStorage in the isolated test home.
 */
class WatchedHistoryStorageTest {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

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

    private fun loadProfile(profileId: Int): Long {
        WatchedRepository.clearLocalState()
        val start = System.nanoTime()
        WatchedRepository.onProfileChanged(profileId)
        return (System.nanoTime() - start) / 1_000_000
    }

    private fun unreadableCopies(profileId: Int): List<String> =
        WatchedStorage.unreadableCopies(profileId).map { it.readText() }

    private fun copyInStore(profileId: Int): String? =
        DesktopStorage.store("nuvio_watched").getString("watched_${profileId}_unreadable")

    private fun saveNow() {
        WatchedRepository.setExpandedFullyWatchedSeriesKeys(setOf("series:tt${System.nanoTime()}"))
        // Saves run in the background (NUVIO-BUG-145): wait until this one is on disk.
        PendingProfileWrites.flushAll()
    }

    private fun storedKeys(profileId: Int): Set<String> =
        json.parseToJsonElement(WatchedStorage.loadPayload(profileId).orEmpty()).jsonObject.keys

    @Test
    fun largeStoredHistory_loadsInFullAndIsKeptOnDisk() {
        val profileId = 41
        val items = (0 until 30_000).map(::item)
        val stored = json.encodeToString(
            StoredWatchedPayload(items = items, deltaInitialized = true, deltaCursorEventId = 77L),
        )
        assertTrue(stored.length > 4 * 1024 * 1024, "fixture is over the old 4 M-character limit")
        WatchedStorage.savePayload(profileId, stored)

        val loadMs = loadProfile(profileId)
        println("WatchedHistoryStorageTest legacy load items=${items.size} chars=${stored.length} loadMs=$loadMs")

        assertEquals(items.size, WatchedRepository.uiState.value.items.size)
        assertEquals(stored, WatchedStorage.loadPayload(profileId), "loading must not change the stored history")
    }

    @Test
    fun largeHistory_savesCompactlyAndLoadsBackUnchanged() {
        val profileId = 42
        val items = (0 until 30_000).map(::item)
        val dirtyKey = watchedItemKey(items[0].type, items[0].id, items[0].season, items[0].episode)
        WatchedStorage.savePayload(
            profileId,
            json.encodeToString(
                StoredWatchedPayload(
                    items = items,
                    fullyWatchedSeriesKeys = setOf("series:tt1000001"),
                    deltaCursorEventId = 77L,
                    deltaInitialized = true,
                    dirtyWatchedKeys = setOf(dirtyKey),
                ),
            ),
        )
        loadProfile(profileId)

        val saveStart = System.nanoTime()
        saveNow()
        val saveMs = (System.nanoTime() - saveStart) / 1_000_000
        val saved = WatchedStorage.loadPayload(profileId).orEmpty()
        val reloadMs = loadProfile(profileId)
        println(
            "WatchedHistoryStorageTest compact save items=${items.size} chars=${saved.length} " +
                "saveMs=$saveMs reloadMs=$reloadMs",
        )

        assertTrue(saved.length <= 4 * 1024 * 1024, "compact history chars=${saved.length}")
        assertEquals(items.toSet(), WatchedRepository.uiState.value.items.toSet())
        val restored = decodeStoredWatchedPayload(json, saved)
        assertTrue(restored.complete)
        assertEquals(77L, restored.payload.deltaCursorEventId)
        assertTrue(restored.payload.deltaInitialized)
        assertEquals(setOf(dirtyKey), restored.payload.dirtyWatchedKeys)
        assertEquals(setOf("series:tt1000001"), restored.payload.fullyWatchedSeriesKeys)
        // An older build reads only the fields it knows: no items and no delta state, so it pulls in full.
        val olderBuildView = json.decodeFromString(StoredWatchedPayload.serializer(), saved)
        assertTrue(olderBuildView.items.isEmpty())
        assertFalse(olderBuildView.deltaInitialized)
        assertEquals(0L, olderBuildView.deltaCursorEventId)
    }

    @Test
    fun smallHistory_keepsTheShapeOlderBuildsRead() {
        val profileId = 43
        val items = (0 until 200).map(::item)
        WatchedStorage.savePayload(profileId, json.encodeToString(StoredWatchedPayload(items = items)))
        loadProfile(profileId)

        WatchedRepository.setExpandedFullyWatchedSeriesKeys(setOf("series:tt1000000"))
        PendingProfileWrites.flushAll()

        assertTrue("items" in storedKeys(profileId))
        assertFalse("itemGroups" in storedKeys(profileId))
        loadProfile(profileId)
        assertEquals(items.toSet(), WatchedRepository.uiState.value.items.toSet())
    }

    @Test
    fun partlyUnreadableHistory_loadsTheReadableItemsAndKeepsTheStoredValue() {
        val profileId = 44
        val good = listOf(item(0), item(1))
        val goodJson = good.joinToString(",") { json.encodeToString(it) }
        val stored = "{\"items\":[$goodJson,{\"id\":\"tt9\",\"type\":\"movie\",\"name\":\"Broken\"," +
            "\"markedAtEpochMs\":\"not a number\"}],\"deltaInitialized\":true,\"deltaCursorEventId\":5}"
        WatchedStorage.savePayload(profileId, stored)

        loadProfile(profileId)

        assertEquals(good.toSet(), WatchedRepository.uiState.value.items.toSet())
        assertEquals(stored, WatchedStorage.loadPayload(profileId), "loading must not change the stored history")
        assertEquals(listOf(stored), unreadableCopies(profileId))

        saveNow()

        val saved = decodeStoredWatchedPayload(json, WatchedStorage.loadPayload(profileId).orEmpty()).payload
        assertFalse(saved.deltaInitialized, "items may be missing, so the next refresh pulls in full")
        assertEquals(0L, saved.deltaCursorEventId)
        assertEquals(listOf(stored), unreadableCopies(profileId), "a save keeps the copy of the unreadable value")
    }

    @Test
    fun historyThatDoesNotParse_isKeptAfterTheNextSave() {
        val profileId = 45
        val full = json.encodeToString(StoredWatchedPayload(items = (0 until 50).map(::item), deltaInitialized = true))
        val truncated = full.substring(0, full.length / 2)
        WatchedStorage.savePayload(profileId, truncated)

        loadProfile(profileId)
        assertTrue(WatchedRepository.uiState.value.items.isEmpty())
        assertEquals(listOf(truncated), unreadableCopies(profileId))

        saveNow()

        assertEquals(listOf(truncated), unreadableCopies(profileId))
    }

    /** NUVIO-BUG-181: the copy is no part of the store that every start reads and every save writes. */
    @Test
    fun unreadableCopy_staysOutOfTheStoreAndIsWrittenOncePerValue() {
        val profileId = 46
        WatchedStorage.savePayload(profileId, "{broken")
        loadProfile(profileId)
        loadProfile(profileId)

        assertEquals(listOf("{broken"), unreadableCopies(profileId), "the same value was kept again at the next start")
        assertNull(copyInStore(profileId))

        WatchedStorage.savePayload(profileId, "{broken again")
        loadProfile(profileId)
        assertEquals(listOf("{broken", "{broken again"), unreadableCopies(profileId), "a second failure replaced the first copy")

        WatchedStorage.removeProfile(profileId)
        assertTrue(unreadableCopies(profileId).isEmpty(), "a deleted profile's copies stay on disk")
    }

    @Test
    fun aCopyAnOlderBuildKeptInTheStore_movesToItsOwnFile() {
        val profileId = 4
        DesktopStorage.store("nuvio_watched").putString("watched_${profileId}_unreadable", "{older")
        // A profile whose id starts with the same digits is left alone.
        WatchedStorage.keepUnreadablePayload(47, "{other")

        loadProfile(profileId)

        assertEquals(listOf("{older"), unreadableCopies(profileId))
        assertNull(copyInStore(profileId))
        assertEquals(listOf("{other"), unreadableCopies(47))
    }
}
