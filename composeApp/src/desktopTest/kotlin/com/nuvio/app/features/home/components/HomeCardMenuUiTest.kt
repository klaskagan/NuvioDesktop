package com.nuvio.app.features.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.AppKeyboardShortcuts
import com.nuvio.app.core.ui.PosterZoomAnchor
import com.nuvio.app.core.ui.PosterZoomAnchorHolder
import com.nuvio.app.core.ui.PosterZoomOverlayCoordinator
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionFolder
import com.nuvio.app.features.details.components.BoardMenuAction
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.HomeRowStyle
import kotlinx.coroutines.runBlocking
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Home design "Poster · menu", "Collection tile · menu" and the Row style panel beside them. */
@OptIn(ExperimentalTestApi::class)
class HomeCardMenuUiTest {
    private val key = "collection_card-menu-fixture"
    private val collection = Collection(
        id = "card-menu-fixture",
        title = "Streaming services",
        folders = listOf(CollectionFolder(id = "netflix", title = "Netflix"), CollectionFolder(id = "apple", title = "Apple TV")),
    )

    @BeforeTest
    fun seed() {
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        HomeCatalogSettingsRepository.onProfileChanged()
        runBlocking { HomeCatalogSettingsRepository.syncCollections(listOf(collection), addons = emptyList()) }
        HomeCatalogSettingsRepository.setRowStyle(key, HomeRowStyle.Automatic)
    }

    @AfterTest
    fun clear() {
        HomeCatalogSettingsRepository.setRowStyle(key, HomeRowStyle.Automatic)
        AppKeyboardShortcuts.clearOverlayEscapes()
        HomeCatalogSettingsRepository.onProfileChanged()
    }

    private fun ComposeUiTest.exists(tag: String) = onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun ComposeUiTest.escape() = runOnIdle { assertTrue(AppKeyboardShortcuts.overlayEscape?.invoke() == true) }

    private fun ComposeUiTest.capture(name: String) {
        waitForIdle()
        val dir = File("build/reports/home-menus").apply { mkdirs() }
        onAllNodes(isRoot()).fetchSemanticsNodes().indices.forEach { i ->
            ImageIO.write(onAllNodes(isRoot())[i].captureToImage().toAwtImage(), "png", File(dir, "$name-$i.png"))
        }
    }

    /** A poster on a page, whose right-click opens its menu as MainAppContent does. */
    private fun ComposeUiTest.showPoster(ran: MutableList<String>) {
        var anchor by mutableStateOf<PosterZoomAnchor?>(null)
        setContent {
            AppEnvironment {
                Box(Modifier.fillMaxSize().background(Color(0xFF14100E))) {
                    Box(Modifier.offset(300.dp, 100.dp)) {
                        Box(
                            Modifier.posterCardClickable({}, { anchor = PosterZoomAnchorHolder.consume() }, zoomCornerRadius = 12.dp)
                                .size(150.dp, 222.dp).background(Color(0xFF2B5C8A)).testTag("poster"),
                        )
                    }
                    anchor?.let {
                        HomeCardContextMenu(
                            title = "The Bear · 2022",
                            anchor = it,
                            actions = listOf(
                                BoardMenuAction("Remove from library", Icons.Rounded.Info, "library", destructive = true) { ran += "library" },
                                BoardMenuAction("Go to details", Icons.Rounded.Info, "details") { ran += "details" },
                                homeCardMenuRowStyleAction(),
                            ),
                            rowStyleKey = key,
                            disintegrateTag = "library",
                            onDismiss = {
                                anchor = null
                                PosterZoomOverlayCoordinator.hide()
                            },
                        )
                    }
                }
            }
        }
        onNodeWithTag("poster").performMouseInput { rightClick(center) }
        waitUntil(timeoutMillis = 5_000) { exists("home_card_menu") }
        waitForIdle()
    }

    @Test
    fun rowStyleOpensBesideTheMenuAndEscGoesBackOneLayerAtATime() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val ran = mutableListOf<String>()
        showPoster(ran)
        val poster = onNodeWithTag("poster").fetchSemanticsNode().boundsInRoot
        val menu = onNodeWithTag("detail_board_context_menu").fetchSemanticsNode().boundsInRoot
        // The menu lines up with the poster at rest; the hovered poster has grown a little around it.
        assertEquals(poster.left, menu.left, 12f)
        assertTrue(menu.top >= poster.bottom, "the menu sits under the poster")
        assertTrue(menu.width in 255f..330f, "the menu hugs its rows (260 dp minimum), was ${menu.width}")
        onNodeWithTag(HomeCardMenuRowStyleTag).assertTextContains("Automatic")
        capture("poster-menu")

        onNodeWithTag(HomeCardMenuRowStyleTag).performClick()
        waitForIdle()
        val panel = onNodeWithTag("home_row_style_picker").fetchSemanticsNode().boundsInRoot
        assertTrue(panel.left >= menu.right, "the panel is right of the menu: $panel vs $menu")
        onNodeWithTag("home_card_menu").assertExists()
        capture("poster-menu-row-style")

        escape()
        waitForIdle()
        onNodeWithTag("home_row_style_picker").assertDoesNotExist()
        onNodeWithTag("home_card_menu").assertExists()
        escape()
        waitForIdle()
        onNodeWithTag("home_card_menu").assertDoesNotExist()
        assertTrue(ran.isEmpty())
        assertFalse(PosterZoomOverlayCoordinator.isVisible)
    }

    @Test
    fun aSizedStyleKeepsBothOpenAndUpdatesTheMenuAndAPlainPickClosesBoth() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPoster(mutableListOf())
        onNodeWithTag(HomeCardMenuRowStyleTag).performClick()
        waitForIdle()
        onNodeWithTag("home_row_style_option_landscape").performClick()
        waitForIdle()
        onNodeWithTag("home_row_style_picker").assertExists()
        escape()
        waitForIdle()
        onNodeWithTag(HomeCardMenuRowStyleTag).assertTextContains("Landscape", substring = true)
        onNodeWithTag(HomeCardMenuRowStyleTag).performClick()
        waitForIdle()
        onNodeWithTag("home_row_style_option_posters").performClick()
        waitForIdle()
        onNodeWithTag("home_row_style_picker").assertDoesNotExist()
        onNodeWithTag("home_card_menu").assertDoesNotExist()
        assertEquals(HomeRowStyle.Posters, HomeCatalogSettingsRepository.uiState.value.rowStyles[key])
    }

    @Test
    fun clickingOutsideTheRowStylePanelClosesTheMenuToo() = runDesktopComposeUiTest(width = 1360, height = 850) {
        showPoster(mutableListOf())
        onNodeWithTag(HomeCardMenuRowStyleTag).performClick()
        waitForIdle()
        onAllNodes(isRoot()).onLast().performMouseInput { click(Offset(40f, 800f)) }
        waitForIdle()
        onNodeWithTag("home_row_style_picker").assertDoesNotExist()
        onNodeWithTag("home_card_menu").assertDoesNotExist()
    }

    /** Remove from library burns the lifted poster, runs once, and the poster is back on the page after. */
    @Test
    fun removingFromTheLibraryBurnsThePosterAndBringsItBack() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val ran = mutableListOf<String>()
        showPoster(ran)
        mainClock.autoAdvance = false
        onNodeWithTag("library").performClick()
        waitUntil(timeoutMillis = 10_000) { mainClock.advanceTimeByFrame(); ran.isNotEmpty() }
        assertTrue(exists("home_card_menu_burning"))
        mainClock.autoAdvance = true
        waitUntil(timeoutMillis = 10_000) { !exists("home_card_menu") }
        assertEquals(listOf("library"), ran)
        val pixel = onNodeWithTag("poster").captureToImage().toAwtImage().getRGB(75, 110)
        assertEquals(0xFF2B5C8A.toInt(), pixel, "the poster is drawn on the page again")
    }

    @Test
    fun collectionTileMenuOpensTheFolderChangesTheStyleAndHidesTheRow() = runDesktopComposeUiTest(width = 1360, height = 850) {
        val opened = mutableListOf<String>()
        var hides = 0
        var style by mutableStateOf(HomeRowStyle.Automatic)
        setContent {
            AppEnvironment {
                CompositionLocalProvider(LocalHomeRowHeader provides HomeRowHeader(onHide = { hides++ })) {
                    Column(Modifier.fillMaxSize().background(Color(0xFF14100E))) {
                        HomeCollectionRowSection(collection, rowStyleKey = key, rowStyle = style, onFolderClick = { _, folder -> opened += folder })
                    }
                }
            }
        }
        fun open() {
            onAllNodesWithText("Netflix", useUnmergedTree = true).onLast().performMouseInput { rightClick(center) }
            waitUntil(timeoutMillis = 5_000) { exists("home_card_menu") }
            waitForIdle()
        }
        open()
        onNodeWithText("NETFLIX · STREAMING SERVICES").assertExists()
        onNodeWithTag("tile_menu_open").assertTextContains("Open Netflix")
        onNodeWithTag(HomeCardMenuRowStyleTag).assertTextContains("Automatic")
        onNodeWithTag("tile_menu_hide").assertTextContains("Hide this row")
        assertTrue(opened.isEmpty(), "right-click must not open the folder")
        capture("tile-menu")
        onNodeWithTag("tile_menu_open").performClick()
        waitForIdle()
        assertEquals(listOf("netflix"), opened)

        // Editorial band swaps the row's layout under the open panel, which must stay for its description.
        open()
        onNodeWithTag(HomeCardMenuRowStyleTag).performClick()
        waitForIdle()
        onNodeWithTag("home_row_style_option_editorial-band").performClick()
        runOnIdle { style = HomeRowStyle.EditorialBand }
        waitForIdle()
        onNodeWithTag("home_row_description_field").assertIsDisplayed()
        escape()
        escape()
        waitForIdle()
        onNodeWithTag("home_card_menu").assertDoesNotExist()

        // The styled layouts' tiles open the same menu.
        onAllNodesWithTag("home_styled_folder_tile", useUnmergedTree = true).onFirst().performMouseInput { rightClick(center) }
        waitUntil(timeoutMillis = 5_000) { exists("home_card_menu") }
        waitForIdle()
        onNodeWithTag("tile_menu_hide").performClick()
        waitForIdle()
        assertEquals(1, hides)
        assertFalse(PosterZoomOverlayCoordinator.isVisible)
    }

    @Test
    fun theRowStylePanelGoesLeftNearTheWindowsEdge() {
        fun place(menu: Rect) = homeRowStylePanelBeside(menu, windowWidth = 1360, panelWidth = 540, margin = 16, gap = 8)
        assertEquals(568 to 300, place(Rect(300f, 300f, 560f, 480f)))
        assertEquals(1080 - 8 - 540 to 300, place(Rect(1080f, 300f, 1340f, 480f)))
        // Neither side fits: the roomier one, which the layout then keeps inside the window.
        assertEquals(868 to 300, place(Rect(500f, 300f, 860f, 480f)))
    }
}
