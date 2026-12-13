package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.ui.CardDepthStyleRepository
import com.nuvio.app.core.ui.PosterCardStyleRepository
import com.nuvio.app.core.ui.PosterHoverStyle
import com.nuvio.app.core.ui.ShellBackdropMode
import com.nuvio.app.features.details.MetaEpisodeCardStyle
import com.nuvio.app.features.details.MetaScreenSectionKey
import com.nuvio.app.features.details.MetaScreenSettingsRepository
import com.nuvio.app.features.settings.desktop.DesktopDetailsSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopNavigationSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopPostersSettingsPage
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Settings → Look in the desktop redesign (design doc Pages → Look): Posters & hover, Details page
 * and Navigation & background. Their controls change the settings and the live previews, and rows
 * that depend on a toggle hide. Writes PNGs to build/reports/settings-look.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopLookPagesTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Writes appearance settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.show(page: @Composable () -> Unit) {
        setContent { AppEnvironment { page() } }
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.state(tag: String): String =
        onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun SkikoComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.capture(name: String) {
        settle()
        val directory = File("build/reports/settings-look").apply { mkdirs() }
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(directory, "$name.png"))
    }

    @Test fun postersAndHover() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        PosterCardStyleRepository.ensureLoaded()
        CardDepthStyleRepository.ensureLoaded()
        val poster = PosterCardStyleRepository.uiState.value
        val depth = CardDepthStyleRepository.uiState.value.enabled
        try {
            runOnIdle {
                PosterCardStyleRepository.setHideLabelsEnabled(false)
                PosterCardStyleRepository.setHoverPreviewEnabled(true)
                PosterCardStyleRepository.setHoverStyle(PosterHoverStyle.ActionsQuickLook)
                CardDepthStyleRepository.setEnabled(false)
            }
            show { DesktopPostersSettingsPage(eyebrow = "Look", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            onNodeWithTag("settings_right_column").assertExists()
            assertTrue("titles=true" in state("posters_live_preview"), state("posters_live_preview"))
            capture("posters-1360")

            // Show titles under posters is today's Hide labels, inverted.
            onNodeWithTag("posters_titles").performClick()
            settle()
            assertTrue(PosterCardStyleRepository.uiState.value.hideLabelsEnabled)
            assertTrue("titles=false" in state("posters_live_preview"), state("posters_live_preview"))

            // The depth effect's rows appear with it.
            assertEquals(0, count("posters_fine_tune"))
            onNodeWithTag("posters_depth").performClick()
            settle()
            assertTrue(CardDepthStyleRepository.uiState.value.enabled)
            assertEquals(1, count("posters_fine_tune"))

            // Open delay only paces Inline expand.
            onNodeWithTag("settings_toc_hover").performClick()
            mainClock.advanceTimeBy(1_000)
            settle()
            assertEquals(0, count("posters_open_delay"))
            onNodeWithTag("posters_hover_style_${PosterHoverStyle.InlineExpand}").performClick()
            settle()
            assertEquals(PosterHoverStyle.InlineExpand, PosterCardStyleRepository.uiState.value.hoverStyle)
            assertEquals(1, count("posters_open_delay"))
            assertTrue("inline=true" in state("posters_live_preview"), state("posters_live_preview"))
        } finally {
            PosterCardStyleRepository.setHideLabelsEnabled(poster.hideLabelsEnabled)
            PosterCardStyleRepository.setHoverStyle(poster.hoverStyle)
            PosterCardStyleRepository.setHoverPreviewEnabled(poster.hoverPreviewEnabled)
            CardDepthStyleRepository.setEnabled(depth)
        }
    }

    @Test fun detailsPage() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        MetaScreenSettingsRepository.ensureLoaded()
        val original = MetaScreenSettingsRepository.uiState.value
        try {
            runOnIdle {
                MetaScreenSettingsRepository.setEpisodeCardStyle(MetaEpisodeCardStyle.Horizontal)
                MetaScreenSettingsRepository.setBlurUnwatchedEpisodes(false)
            }
            show { DesktopDetailsSettingsPage(eyebrow = "Look", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            capture("details-1360")
            onNodeWithTag("details_episode_cards_${MetaEpisodeCardStyle.List}").performClick()
            onNodeWithTag("details_blur").performClick()
            settle()
            assertEquals(MetaEpisodeCardStyle.List, MetaScreenSettingsRepository.uiState.value.episodeCardStyle)
            assertTrue(MetaScreenSettingsRepository.uiState.value.blurUnwatchedEpisodes)
            assertTrue("cards=List blur=true" in state("details_live_preview"), state("details_live_preview"))
            // The preview lists the board's tabs (Episodes, Your stats, Cast ...), not section names, and follows a hidden section.
            assertTrue("tabs=Episodes|Stats|" in state("details_live_preview"), state("details_live_preview"))
            runOnIdle { MetaScreenSettingsRepository.setEnabled(MetaScreenSectionKey.EPISODES, false) }
            settle()
            assertTrue("Episodes" !in state("details_live_preview").substringAfter("tabs="), state("details_live_preview"))
            assertTrue("Stats" !in state("details_live_preview").substringAfter("tabs="), state("details_live_preview"))

            // Tabs and order opens the section list as a sub-page with Back.
            onNodeWithTag("settings_toc_sections").performClick()
            mainClock.advanceTimeBy(1_000)
            settle()
            onNodeWithTag("details_tabs_order").performClick()
            settle()
            assertEquals(0, count("details_tabs_order"))
            capture("details-tabs-order")
        } finally {
            MetaScreenSettingsRepository.setEpisodeCardStyle(original.episodeCardStyle)
            MetaScreenSettingsRepository.setBlurUnwatchedEpisodes(original.blurUnwatchedEpisodes)
            MetaScreenSettingsRepository.setEnabled(MetaScreenSectionKey.EPISODES, original.items.first { it.key == MetaScreenSectionKey.EPISODES }.enabled)
        }
    }

    @Test fun navigationAndBackground() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        ThemeSettingsRepository.ensureLoaded()
        val layout = ThemeSettingsRepository.desktopNavigationLayout.value
        val backdrop = ThemeSettingsRepository.shellBackdrop.value
        try {
            runOnIdle {
                ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.TopBar)
                ThemeSettingsRepository.setShellBackdrop(ShellBackdropMode.Ambient)
            }
            show { DesktopNavigationSettingsPage(eyebrow = "Look", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            capture("navigation-1360")
            onNodeWithTag("navigation_layout_${DesktopNavigationLayout.Sidebar}").performClick()
            onNodeWithTag("navigation_backdrop_${ShellBackdropMode.Mesh}").performClick()
            settle()
            assertEquals(DesktopNavigationLayout.Sidebar, ThemeSettingsRepository.desktopNavigationLayout.value)
            assertEquals(ShellBackdropMode.Mesh, ThemeSettingsRepository.shellBackdrop.value)
            assertTrue("sidebar=true" in state("navigation_live_preview"), state("navigation_live_preview"))
            assertTrue("backdrop=Mesh" in state("navigation_live_preview"), state("navigation_live_preview"))
        } finally {
            ThemeSettingsRepository.setDesktopNavigationLayout(layout)
            ThemeSettingsRepository.setShellBackdrop(backdrop)
        }
    }
}
