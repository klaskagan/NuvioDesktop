package com.nuvio.app.features.settings.desktop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.features.settings.DesktopHiddenChoices
import com.nuvio.app.features.settings.HiddenRows
import com.nuvio.app.features.settings.ShownBy
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.features.settings.SettingsSearchTarget
import com.nuvio.app.features.settings.desktopHiddenRows
import com.nuvio.app.features.settings.markedHidden
import com.nuvio.app.features.settings.needsLine
import com.nuvio.app.features.settings.settingsSearchEntries
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Rows a switch hides on their page say which switch shows them in Settings search and the ⌘K
 * palette (a "Top sheen" hit opened Posters & hover with Depth effect off, 4 Dec 2026).
 */
@OptIn(ExperimentalTestApi::class)
class SettingsHiddenRowsTest {
    private fun entry(key: String, title: String) = SettingsSearchEntry(
        key = key, title = title, description = "", page = "", section = "", category = "",
        icon = Icons.Default.Settings, target = SettingsSearchTarget.Page(SettingsPage.PosterCustomization),
    )

    private val entries = listOf(
        entry("hover-preview-enabled", "Hover preview"),
        entry("hover-trailers", "Trailers in the preview"),
        entry("hover-trailer-sound", "Sound"),
        entry("poster-hover-mode", "On hover"),
    )

    @Test fun aRowBehindAnOffSwitchNamesTheOutermostSwitchThatIsOff() {
        val bothOff = entries.markedHidden(
            listOf(
                HiddenRows("hover-preview-enabled", false, listOf("poster-hover-mode", "hover-trailers", "hover-trailer-sound")),
                HiddenRows("hover-trailers", false, listOf("hover-trailer-sound")),
            ),
        ).associate { it.key to it.needs }
        assertNull(bothOff["hover-preview-enabled"])
        assertEquals("Hover preview", bothOff["hover-trailer-sound"])
        assertEquals("Hover preview", bothOff["poster-hover-mode"])

        val innerOff = entries.markedHidden(
            listOf(
                HiddenRows("hover-preview-enabled", true, listOf("poster-hover-mode", "hover-trailers", "hover-trailer-sound")),
                HiddenRows("hover-trailers", false, listOf("hover-trailer-sound")),
            ),
        ).associate { it.key to it.needs }
        assertEquals("Trailers in the preview", innerOff["hover-trailer-sound"])
        assertNull(innerOff["poster-hover-mode"])
    }

    @Test fun everyHiddenRowAndSwitchIsInTheDesktopRegistry() = runDesktopComposeUiTest {
        var keys = emptySet<String>()
        setContent {
            keys = settingsSearchEntries(
                isTablet = true, pluginsEnabled = true, notificationsEnabled = true, externalPlayerSupported = true,
                supportersContributorsPageEnabled = true, accountDeletionEnabled = true, personalMediaAddonCopyEnabled = true,
                liquidGlassNativeTabBarSupported = false, switchProfileAvailable = true, checkForUpdatesAvailable = true,
            ).map { it.key }.toSet()
        }
        waitForIdle()
        val hides = ShownBy(shows = false, option = "Option")
        val table = desktopHiddenRows(
            false, false, false, false, false, false,
            continueWatching = false, cwThumbnails = false,
            choices = DesktopHiddenChoices(hides, hides, hides, hides, hides),
        )
        val missing = table.flatMap { listOf(it.switchKey) + it.rowKeys }.filterNot { it in keys }
        // P2P rows only exist where the build allows P2P streaming.
        assertTrue(missing.all { it.startsWith("playback-p2p-") }, "not in the registry: $missing")
    }

    // Rows a choice hides name the choice and the option that shows them (owner, 6 Dec 2026).
    @Test fun aRowBehindAChoiceSaysWhichOptionShowsIt() {
        val rows = listOf(
            entry("playback-stream-mode", "When you play"),
            entry("playback-regex-pattern", "Pattern"),
            entry("playback-reuse-last-link", "Reuse the last link"),
        )
        fun marked(regex: Boolean) = rows.markedHidden(
            desktopHiddenRows(
                true, true, true, true, true, true,
                choices = DesktopHiddenChoices(patternMode = ShownBy(regex, "Match a pattern")),
            ),
        ).associateBy { it.key }
        val pattern = marked(regex = false).getValue("playback-regex-pattern")
        assertEquals("When you play", pattern.needs)
        assertEquals("Match a pattern", pattern.needsOption)
        assertEquals("Set When you play to Match a pattern to see it", pattern.needsLine("Turn on \u0000 to see it", "Set \u0000 to \u0001 to see it"))
        assertNull(marked(regex = false).getValue("playback-reuse-last-link").needs)
        assertNull(marked(regex = true).getValue("playback-regex-pattern").needs)
        // A switch still says Turn on.
        val switchRow = entries.markedHidden(listOf(HiddenRows("hover-preview-enabled", false, listOf("hover-trailers")))).single { it.key == "hover-trailers" }
        assertEquals("Turn on Hover preview to see it", switchRow.needsLine("Turn on \u0000 to see it", "Set \u0000 to \u0001 to see it"))
    }

    @Test fun anOffSwitchOutsideAChoiceIsNamedFirst() {
        val rows = listOf(
            entry("continue-watching-show-continue-watching", "Show Continue watching"),
            entry("continue-watching-card-style", "Card style"),
            entry("continue-watching-episode-thumbnails", "Episode stills"),
            entry("continue-watching-blur-next-up", "Blur"),
        )
        fun marked(visible: Boolean, still: Boolean, thumbnails: Boolean) = rows.markedHidden(
            desktopHiddenRows(
                true, true, true, true, true, true,
                continueWatching = visible, cwThumbnails = thumbnails,
                choices = DesktopHiddenChoices(cwStill = ShownBy(still, "Card")),
            ),
        ).associate { it.key to (it.needs to it.needsOption) }
        assertEquals("Show Continue watching" to null, marked(visible = false, still = false, thumbnails = false)["continue-watching-blur-next-up"])
        assertEquals("Card style" to "Card", marked(visible = true, still = false, thumbnails = false)["continue-watching-blur-next-up"])
        assertEquals("Episode stills" to null, marked(visible = true, still = true, thumbnails = false)["continue-watching-blur-next-up"])
        assertEquals(null to null, marked(visible = true, still = true, thumbnails = true)["continue-watching-blur-next-up"])
    }
}
