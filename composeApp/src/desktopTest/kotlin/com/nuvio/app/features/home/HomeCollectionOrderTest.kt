package com.nuvio.app.features.home

import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionFolder
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * NUVIO-BUG-132: an order picked on Home for collection rows survives a change to the list of
 * collections (import, new, deleted). Only a reorder in Settings › Your collections re-sorts them.
 */
class HomeCollectionOrderTest {
    private val profileField = ProfileRepository.javaClass.getDeclaredField("activeProfileIndex")
        .apply { isAccessible = true }
    private val originalProfile = profileField.getInt(ProfileRepository)

    @BeforeTest
    fun isolate() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        CollectionRepository.clearLocalState()
        HomeCatalogSettingsStorage.savePayload("{}", profileId = 43)
        profileField.setInt(ProfileRepository, 43)
        HomeCatalogSettingsRepository.onProfileChanged()
    }

    @AfterTest
    fun restore() {
        profileField.setInt(ProfileRepository, originalProfile)
        HomeCatalogSettingsRepository.clearLocalState()
        CollectionRepository.clearLocalState()
    }

    @Test
    fun aChangedListOfCollectionsKeepsTheOrderPickedOnHome() = runBlocking {
        sync("a", "b", "c")
        assertEquals(listOf("a", "b", "c"), collectionRows())

        HomeCatalogSettingsRepository.applyVisibleOrder(listOf("c", "a", "b").map(::key))
        assertEquals(listOf("c", "a", "b"), collectionRows())

        // A new collection joins at the end without moving the others.
        sync("a", "b", "c", "d")
        assertEquals(listOf("c", "a", "b", "d"), collectionRows())

        // A deleted one leaves, and so does its stored entry.
        sync("a", "c", "d")
        assertEquals(listOf("c", "a", "d"), collectionRows())
        assertFalse(HomeCatalogSettingsRepository.hasPreference(key("b")))
        assertFalse(HomeCatalogSettingsRepository.exportToSyncPayload().items.any { it.key == key("b") })

        // The kept order is saved: a reload of the profile reads it back.
        HomeCatalogSettingsRepository.onProfileChanged()
        sync("a", "c", "d")
        assertEquals(listOf("c", "a", "d"), collectionRows())
    }

    @Test
    fun aReorderInYourCollectionsStillReordersTheHomeRows() = runBlocking {
        sync("a", "b", "c")
        HomeCatalogSettingsRepository.applyVisibleOrder(listOf("c", "a", "b").map(::key))

        // CollectionRepository.moveByIndex calls reorderCollections, then Home's collector syncs the new list.
        HomeCatalogSettingsRepository.reorderCollections(collections("b", "c", "a"))
        assertEquals(listOf("b", "c", "a"), collectionRows())
        sync("b", "c", "a")
        assertEquals(listOf("b", "c", "a"), collectionRows())

        // The same collections in a new order (a Settings reorder synced from another device).
        sync("a", "b", "c")
        assertEquals(listOf("a", "b", "c"), collectionRows())
    }

    @Test
    fun aPinnedCollectionStaysOnTopWhenTheListChanges() = runBlocking {
        sync("a", "b", "c")
        HomeCatalogSettingsRepository.applyVisibleOrder(listOf("c", "a", "b").map(::key))

        HomeCatalogSettingsRepository.syncCollections(
            collections("a", "b", "c", "d").map { if (it.id == "d") it.copy(pinToTop = true) else it },
            addons = emptyList(),
        )
        assertEquals(listOf("d", "c", "a", "b"), collectionRows())
    }

    private suspend fun sync(vararg ids: String) {
        HomeCatalogSettingsRepository.syncCollections(collections(*ids), addons = emptyList())
    }

    private fun collectionRows() = HomeCatalogSettingsRepository.uiState.value.items
        .filter { it.isCollection }
        .map { it.key.removePrefix("collection_") }

    private fun key(id: String) = "collection_$id"

    private fun collections(vararg ids: String) = ids.map { id ->
        Collection(id = id, title = id.uppercase(), folders = listOf(CollectionFolder(id = "f", title = "F")))
    }
}
