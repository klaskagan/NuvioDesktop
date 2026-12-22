package com.nuvio.app

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.features.catalog.CatalogRepository
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.collection.CollectionFolder
import com.nuvio.app.features.collection.FolderDetailRepository
import com.nuvio.app.features.collection.FolderDetailUiState
import com.nuvio.app.features.collection.FolderTab
import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.servers.ServerCandidate
import com.nuvio.app.features.servers.ServerCapability
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerItemDetails
import com.nuvio.app.features.servers.ServerItemRef
import com.nuvio.app.features.servers.ServerLibrary
import com.nuvio.app.features.servers.ServerMediaKind
import com.nuvio.app.features.servers.ServerPage
import com.nuvio.app.features.servers.ServerPlaybackRequest
import com.nuvio.app.features.servers.ServerPlaybackSession
import com.nuvio.app.features.servers.ServerProvider
import com.nuvio.app.features.servers.ServerProviders
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.servers.ServerSession
import com.nuvio.app.features.servers.ServerTitle
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.nuvio.app.navigation.CatalogRoute
import com.nuvio.app.navigation.FolderDetailRoute
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-175: a media-server library page and a collection opened from it are both See all pages
 * over the one app-wide CatalogRepository. Back re-enters the library page, which loads itself again,
 * and then the collection page's route cleanup cleared the shared repository: the library page was
 * left empty. Real app, real poster click and Back button, an in-memory media server (no Plex or Jellyfin).
 */
@OptIn(ExperimentalTestApi::class)
class LibraryCollectionBackNavigationTest {
    @Test fun backFromACollectionKeepsTheLibraryPageTitles() = runDesktopComposeUiTest(width = 1440, height = 1000) {
        assumeTrue("Run with -I scripts/desktop-ui-tests.init.gradle", System.getProperty("nuvio.test.isolatedHome") == "true")
        ThemeSettingsRepository.ensureLoaded()
        TmdbSettingsRepository.setEnabled(false)
        CatalogRepository.clear()
        val connection = installServer()
        try {
            val target = CatalogTarget.Server(connection.id, COLLECTIONS.id, COLLECTIONS.kind.contentType)
            val launchId = CatalogLaunchStore.put(CatalogLaunch(title = "Collections", subtitle = "Box", target = target))
            setContent {
                AppEnvironment {
                    MainAppContent(initialRoute = CatalogRoute(launchId, "Collections", "Box"), ownsAppRuntime = false, showLaunchOverlay = false)
                }
            }
            waitForPoster("Library collection 2")
            onAllNodes(hasText("Library collection 2") and hasClickAction()).onFirst().performClick()
            waitForPoster("Collection movie 1")
            // The page's Back sits in its filter row once that row is pinned at the top.
            onNodeWithTag("catalog_grid").performScrollToKey("filter_room")
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("page_back").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithTag("page_back").onLast().performClick()
            waitForIdle()
            val restored = runCatching { waitForPoster("Library collection 2", timeoutMillis = 10_000) }.isSuccess
            assertTrue(restored, "Back from the collection left the library page without its titles: ${CatalogRepository.uiState.value}")
            assertEquals(0, onAllNodes(hasText("Collection movie 1") and hasClickAction()).fetchSemanticsNodes().size)
        } finally {
            CatalogRepository.clear()
            ServerRepository.remove(connection.id)
            ServerProviders.registered.removeAll { it.id == PROVIDER_ID }
        }
    }

    /** The same cleanup for folder pages: closing one folder page must not clear another that is showing. */
    @Test fun closingAnotherFolderPageKeepsTheShownFolder() {
        val repo = FolderDetailRepository
        fun field(name: String) = repo.javaClass.getDeclaredField(name).apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val state = field("_uiState").get(repo) as MutableStateFlow<FolderDetailUiState>
        val shown = FolderDetailUiState(
            folder = CollectionFolder("a", "Folder A"),
            collectionId = "c",
            tabs = listOf(FolderTab(label = "Tab", isLoading = false, items = listOf(MetaPreview("tt1", "movie", "One")))),
            isLoading = false,
        )
        try {
            FolderDetailRepository.clear()
            field("activeCollectionId").set(repo, "c")
            field("activeFolderId").set(repo, "a")
            state.value = shown
            disposeRouteResources(FolderDetailRoute(collectionId = "c", folderId = "b"))
            assertEquals(shown, FolderDetailRepository.uiState.value, "closing folder B cleared folder A")
            disposeRouteResources(FolderDetailRoute(collectionId = "c", folderId = "a"))
            assertEquals(FolderDetailUiState(), FolderDetailRepository.uiState.value, "closing folder A keeps its state")
        } finally {
            FolderDetailRepository.clear()
        }
    }

    private fun ComposeUiTest.waitForPoster(name: String, timeoutMillis: Long = 15_000) {
        waitUntil(timeoutMillis = timeoutMillis) { onAllNodes(hasText(name) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun installServer(): ServerConnection {
        ServerProviders.registered.removeAll { it.id == PROVIDER_ID }
        ServerProviders.registered += CollectionsProvider()
        val connection = ServerConnection(
            id = "cbug175",
            providerId = PROVIDER_ID,
            name = "Box",
            address = "https://fake.example",
            remoteServerId = "server-1",
            remoteUserId = "user-1",
            userName = "viewer",
            credentialRef = "kcbug175",
            libraries = listOf(COLLECTIONS),
        )
        ServerRepository.store(connection, token = "token")
        return connection
    }

    /** A media server with one library of collections; every collection holds the same two movies. */
    private class CollectionsProvider : ServerProvider {
        override val id = PROVIDER_ID
        override val displayName = "Fake"
        override val minimumVersion = "1.0"
        override val capabilities = emptySet<ServerCapability>()

        override suspend fun libraries(session: ServerSession) = listOf(COLLECTIONS)

        override suspend fun libraryPage(session: ServerSession, library: ServerLibrary, start: Int, limit: Int): ServerPage<ServerTitle> {
            val titles = (1..3).map { title(session, "c$it", "collection", "Library collection $it") }
            return ServerPage(titles.drop(start).take(limit), titles.size)
        }

        override suspend fun collectionPage(session: ServerSession, collectionId: String, start: Int, limit: Int): ServerPage<ServerTitle> {
            val titles = (1..2).map { title(session, "m$it", "movie", "Collection movie $it") }
            return ServerPage(titles.drop(start).take(limit), titles.size)
        }

        override suspend fun details(session: ServerSession, itemId: String) = ServerItemDetails(
            meta = MetaDetails(id = ServerItemRef(session.connection.id, itemId).encode(), type = "movie", name = itemId),
            externalIds = com.nuvio.app.features.tracking.TrackingExternalIds(),
        )

        override suspend fun candidates(session: ServerSession, itemId: String) = emptyList<ServerCandidate>()

        override suspend fun preparePlayback(session: ServerSession, request: ServerPlaybackRequest): ServerPlaybackSession =
            error("not played in this test")

        private fun title(session: ServerSession, itemId: String, type: String, name: String) = ServerTitle(
            MetaPreview(id = ServerItemRef(session.connection.id, itemId).encode(), type = type, name = name),
        )
    }

    private companion object {
        const val PROVIDER_ID = "fake-collections"
        val COLLECTIONS = ServerLibrary(id = "30", name = "Collections", kind = ServerMediaKind.COLLECTION)
    }
}
