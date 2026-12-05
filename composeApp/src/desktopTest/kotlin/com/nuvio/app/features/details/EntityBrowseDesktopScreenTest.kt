package com.nuvio.app.features.details

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.search.DiscoveryKind
import com.nuvio.app.features.search.discoveryToday
import com.nuvio.app.features.tmdb.TmdbEntityHeader
import com.nuvio.app.features.tmdb.TmdbEntityKind
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The company and network page on desktop is the streaming service page with the brand's name and
 * facts above the hero. TMDB is off here, so the rows show their retry state: the page's shared
 * rows are covered by the streaming page's tests.
 */
@OptIn(ExperimentalTestApi::class)
class EntityBrowseDesktopScreenTest {
    @Test fun aCompanyShowsItsNameFactsAndTheTabs() = runDesktopComposeUiTest(width = 1440, height = 1000) {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        show(TmdbEntityKind.COMPANY, 3, "Pixar")
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("entity_browse_company:3").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("entity_browse_name").assertTextEquals("Pixar")
        // Only the kind is known until TMDB answers; the line is there from the first frame.
        onNodeWithTag("entity_browse_facts").assertTextEquals("Production Company")
        onNodeWithTag("streaming_tabs_bar").assertIsDisplayed()
        onNodeWithTag("tag_scope_tabs").assertIsDisplayed()
        // No description, so no About.
        assertEquals(0, onAllNodesWithTag("entity_browse_about").fetchSemanticsNodes().size)
        save("company")
    }

    @Test fun aNetworkHasShowsOnlySoItGetsNoTabs() = runDesktopComposeUiTest(width = 1440, height = 1000) {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        show(TmdbEntityKind.NETWORK, 49, "HBO")
        waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("entity_browse_network:49").fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("entity_browse_name").assertTextEquals("HBO")
        onNodeWithTag("entity_browse_facts").assertTextEquals("Network")
        onNodeWithTag("streaming_tabs_bar").assertIsDisplayed()
        assertEquals(0, onAllNodesWithTag("tag_scope_tabs").fetchSemanticsNodes().size)
        save("network")
    }

    @Test fun aNetworkLoadsShowsAndACompanyLoadsBoth() {
        val today = discoveryToday()
        val network = entityBrowseDiscovery(TmdbEntityKind.NETWORK, 49, "HBO")
        assertEquals(DiscoveryKind.Network, network.kind)
        runBlocking {
            assertEquals(mapOf("with_networks" to "49"), network.filters(television = true, country = null, today = today))
            assertNull(network.filters(television = false, country = null, today = today))
            val company = entityBrowseDiscovery(TmdbEntityKind.COMPANY, 3, "Pixar")
            assertEquals(mapOf("with_companies" to "3"), company.filters(television = true, country = null, today = today))
            assertEquals(mapOf("with_companies" to "3"), company.filters(television = false, country = null, today = today))
        }
    }

    @Test fun factsListWhatIsKnownInOrder() {
        val header = TmdbEntityHeader(3, TmdbEntityKind.COMPANY, "Pixar", null, originCountry = "US", secondaryLabel = "Emeryville, California", description = null)
        assertEquals("Production Company", entityBrowseFacts("Production Company", null, null))
        assertEquals(
            "Production Company · Emeryville, California · US · 212 titles",
            entityBrowseFacts("Production Company", header, "212 titles"),
        )
        assertEquals("Network · US", entityBrowseFacts("Network", header.copy(secondaryLabel = " "), null))
    }

    private fun ComposeUiTest.show(kind: TmdbEntityKind, id: Int, name: String) {
        TmdbSettingsRepository.setEnabled(false)
        EntityBrowseSessions.clear()
        setContent {
            AppEnvironment {
                TmdbEntityBrowseDesktopScreen(
                    entityKind = kind,
                    entityId = id,
                    entityName = name,
                    isTopRoute = true,
                    onBack = {},
                    onOpenMeta = {},
                    onPosterLongClick = null,
                )
            }
        }
    }

    private fun ComposeUiTest.save(name: String) {
        val dir = File("build/reports/entity-browse").apply { mkdirs() }
        ImageIO.write(onAllNodes(isRoot()).onLast().captureToImage().toAwtImage(), "png", File(dir, "$name.png"))
    }
}
