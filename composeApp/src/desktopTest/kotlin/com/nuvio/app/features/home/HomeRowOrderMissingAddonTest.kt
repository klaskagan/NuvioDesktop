package com.nuvio.app.features.home

import com.nuvio.app.features.addons.AddonCatalog
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.ManagedAddon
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

/**
 * NUVIO-BUG-134: a profile can hold saved Home rows of an addon that is not installed. Every reorder
 * renumbered only the rows that exist now, so those saved rows ended up sharing a position number with
 * another row and lost their place for when the addon comes back.
 */
class HomeRowOrderMissingAddonTest {
    private val profileField = ProfileRepository.javaClass.getDeclaredField("activeProfileIndex")
        .apply { isAccessible = true }
    private val originalProfile = profileField.getInt(ProfileRepository)

    private val mine = addon("mine", "a", "b", "c")
    private val gone = addon("gone", "x", "y")

    @BeforeTest
    fun isolate() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        CollectionRepository.clearLocalState()
        // Saved order: a, x, b, y, c. The addon "gone" (x, y) is not installed when the test starts.
        val saved = listOf("mine:movie:a", "gone:movie:x", "mine:movie:b", "gone:movie:y", "mine:movie:c")
            .mapIndexed { order, key -> """{"key":"$key","order":$order}""" }
            .joinToString(",")
        HomeCatalogSettingsStorage.savePayload("""{"items":[$saved]}""", profileId = PROFILE)
        profileField.setInt(ProfileRepository, PROFILE)
        HomeCatalogSettingsRepository.onProfileChanged()
        runBlocking { HomeCatalogSettingsRepository.syncCatalogs(listOf(mine)) }
        assertEquals(listOf("a", "b", "c"), rows())
    }

    @AfterTest
    fun restore() {
        profileField.setInt(ProfileRepository, originalProfile)
        HomeCatalogSettingsRepository.clearLocalState()
        CollectionRepository.clearLocalState()
    }

    @Test
    fun movingARowUpOrDownKeepsEveryPositionUnique() = runBlocking {
        HomeCatalogSettingsRepository.moveDown("mine:movie:a")
        assertEquals(listOf("b", "a", "c"), rows())
        assertPositionsAreUnique()

        HomeCatalogSettingsRepository.moveUp("mine:movie:c")
        assertEquals(listOf("b", "c", "a"), rows())
        assertPositionsAreUnique()
        assertEquals(listOf("b", "x", "c", "y", "a"), rowsOnceTheAddonIsBack())
    }

    @Test
    fun draggingARowInSettingsKeepsEveryPositionUnique() = runBlocking {
        HomeCatalogSettingsRepository.moveByIndex(fromIndex = 2, toIndex = 0)
        assertEquals(listOf("c", "a", "b"), rows())
        assertPositionsAreUnique()
        assertEquals(listOf("c", "x", "a", "y", "b"), rowsOnceTheAddonIsBack())
    }

    @Test
    fun anOrderPickedOnHomeKeepsEveryPositionUnique() = runBlocking {
        HomeCatalogSettingsRepository.applyVisibleOrder(listOf("mine:movie:c", "mine:movie:a", "mine:movie:b"))
        assertEquals(listOf("c", "a", "b"), rows())
        assertPositionsAreUnique()
        assertEquals(listOf("c", "x", "a", "y", "b"), rowsOnceTheAddonIsBack())
    }

    @Test
    fun reorderingCollectionsKeepsEveryPositionUnique() = runBlocking {
        val collections = collections("k", "m")
        HomeCatalogSettingsRepository.syncCollections(collections, addons = listOf(mine))
        assertEquals(listOf("a", "b", "c", "collection_k", "collection_m"), rows())
        assertPositionsAreUnique()

        HomeCatalogSettingsRepository.reorderCollections(collections.reversed())
        assertEquals(listOf("a", "b", "c", "collection_m", "collection_k"), rows())
        assertPositionsAreUnique()
        assertEquals(
            listOf("a", "x", "b", "y", "c", "collection_m", "collection_k"),
            rowsOnceTheAddonIsBack(collections.reversed()),
        )
    }

    @Test
    fun aPinnedCollectionGoingOnTopKeepsEveryPositionUnique() = runBlocking {
        val collections = collections("k", "p").map { if (it.id == "p") it.copy(pinToTop = true) else it }
        HomeCatalogSettingsRepository.syncCollections(collections, addons = listOf(mine))
        assertEquals(listOf("collection_p", "a", "b", "c", "collection_k"), rows())
        assertPositionsAreUnique()
        assertEquals(
            listOf("collection_p", "x", "a", "y", "b", "c", "collection_k"),
            rowsOnceTheAddonIsBack(collections),
        )
    }

    /** Every saved row, installed or not, holds a position number of its own. */
    private fun assertPositionsAreUnique() {
        val positions = HomeCatalogSettingsRepository.snapshot().preferences.mapValues { it.value.order }
        assertEquals(positions.size, positions.values.toSet().size, "two saved rows share a position: $positions")
    }

    /** Reloads the saved settings, as after a restart, with the missing addon installed again. */
    private suspend fun rowsOnceTheAddonIsBack(collections: List<Collection> = emptyList()): List<String> {
        HomeCatalogSettingsRepository.onProfileChanged()
        HomeCatalogSettingsRepository.syncCatalogs(listOf(mine, gone))
        if (collections.isNotEmpty()) {
            HomeCatalogSettingsRepository.syncCollections(collections, addons = listOf(mine, gone))
        }
        assertPositionsAreUnique()
        return rows()
    }

    private fun rows() = HomeCatalogSettingsRepository.uiState.value.items.map { it.key.substringAfterLast(':') }

    private fun collections(vararg ids: String) = ids.map { id ->
        Collection(id = id, title = id.uppercase(), folders = listOf(CollectionFolder(id = "f", title = "F")))
    }

    // Built directly: AddonRepository.addAddon would send a real backend call.
    private fun addon(id: String, vararg catalogs: String) = ManagedAddon(
        manifestUrl = "https://$id.example.com/manifest.json",
        manifest = AddonManifest(
            id = id,
            name = id,
            description = "",
            version = "1",
            resources = emptyList(),
            types = listOf("movie"),
            catalogs = catalogs.map { AddonCatalog(type = "movie", id = it, name = it) },
            transportUrl = "https://$id.example.com",
        ),
    )

    private companion object {
        const val PROFILE = 44
    }
}
