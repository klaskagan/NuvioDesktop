package com.nuvio.app.features.search

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionFolder
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionSource
import com.nuvio.app.features.collection.StreamingCollection
import com.nuvio.app.features.collection.TmdbCollectionFilters
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.MetaPreview
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A service's own rows (Lucasfilm, Marvel…) show one by one as they load. Waiting for the slowest
 * one held every Collage banner on the Disney+ page back by seconds (1 Dec 2026).
 */
@OptIn(ExperimentalTestApi::class)
class StreamingCollectionRowsProgressTest {
    @Test fun aReadyRowShowsWhileASlowerOneIsStillLoading() = runDesktopComposeUiTest {
        val spec = streamingProviderSpecs.first { it.name == "Disney+" }
        val sources = listOf("Lucasfilm", "Marvel").map { CollectionSource(
                provider = "tmdb", tmdbSourceType = "DISCOVER", title = it, mediaType = "BOTH", sortBy = "popularity.desc",
                filters = TmdbCollectionFilters(withCompanies = "1", withWatchProviders = "337"),
            ) }
        val previous = CollectionRepository.collections.value
        CollectionRepository.setCollections(
            listOf(Collection(StreamingCollection.ID, "Streaming", folders = listOf(CollectionFolder(StreamingCollection.folderId(spec), "Disney+", sources = sources)))),
        )
        fun row(title: String) = HomeCatalogSection(
            key = title, title = title, subtitle = "Disney+", addonName = "",
            target = CatalogTarget.CollectionSource(StreamingCollection.ID, StreamingCollection.folderId(spec), title, "movie"),
            items = listOf(MetaPreview("tmdb:$title", "movie", title)),
        )
        // The page reads the folder from the repository, as the app does.
        waitUntil(timeoutMillis = 5_000) { StreamingCollection.folderFor(CollectionRepository.collections.value, "Disney+")?.resolvedSources?.size == 2 }
        val marvelLoaded = CompletableDeferred<Unit>()
        lateinit var rows: List<HomeCatalogSection>
        try {
            setContent {
                rows = rememberStreamingCollectionRows(
                    selection = searchProviderDiscovery("Disney+"),
                    region = "GB",
                    addons = emptyList(),
                    active = true,
                    filterResults = { it },
                    loadRows = { _, _, _, _, onRows ->
                        onRows(listOf(row("Lucasfilm")))
                        marvelLoaded.await()
                        listOf(row("Lucasfilm"), row("Marvel")).also(onRows)
                    },
                )
            }
            runOnIdle { assertEquals(listOf("Lucasfilm"), rows.map { it.title }) }
            marvelLoaded.complete(Unit)
            runOnIdle { assertEquals(listOf("Lucasfilm", "Marvel"), rows.map { it.title }) }
        } finally {
            CollectionRepository.setCollections(previous)
        }
    }
}
