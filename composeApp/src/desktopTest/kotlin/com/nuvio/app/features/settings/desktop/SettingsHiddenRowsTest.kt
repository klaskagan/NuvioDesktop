package com.nuvio.app.features.settings.desktop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.features.settings.HiddenRows
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.features.settings.SettingsSearchTarget
import com.nuvio.app.features.settings.desktopHiddenRows
import com.nuvio.app.features.settings.markedHidden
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
        val table = desktopHiddenRows(false, false, false, false, false, false)
        val missing = table.flatMap { listOf(it.switchKey) + it.rowKeys }.filterNot { it in keys }
        // P2P rows only exist where the build allows P2P streaming.
        assertTrue(missing.all { it.startsWith("playback-p2p-") }, "not in the registry: $missing")
    }
}
