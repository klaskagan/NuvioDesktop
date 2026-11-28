package com.nuvio.app.features.settings.desktop

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import com.nuvio.app.features.addons.AddonManifest
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.features.settings.SettingsSearchTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Settings search over the setting registry (design doc "Settings search" frames). */
class DesktopSettingsSearchIndexTest {
    private fun entry(key: String, title: String, page: SettingsPage, description: String = "") = SettingsSearchEntry(
        key = key, title = title, description = description, page = "", section = "", category = "",
        icon = Icons.Default.Settings, target = SettingsSearchTarget.Page(page),
    )

    private val entries = listOf(
        entry("audio-lang", "Preferred audio language", SettingsPage.PlaybackAudio),
        entry("sub-lang", "Preferred language", SettingsPage.PlaybackSubtitles, "Subtitles"),
        entry("sub-size", "Subtitle size", SettingsPage.PlaybackSubtitles),
        entry("skip-intro", "Skip intro", SettingsPage.PlaybackSkipSegments),
        entry("up-next", "Show up next", SettingsPage.PlaybackUpNext),
    )
    private val destinations = DesktopSettingsDestination.entries.toList()
    private val titles = destinations.associateWith { it.name }

    @Test fun groupsMatchesByRailPageInRailOrderWithLabelMatchesFirst() {
        val results = desktopSettingsSearch("subtit", entries, destinations, titles)
        assertEquals(listOf(DesktopSettingsDestination.Subtitles), results.groups.map { it.destination })
        // "Subtitle size" matches on its label, "Preferred language" only on its description.
        assertEquals(listOf("sub-size", "sub-lang"), results.groups.single().entries.map { it.key })
        assertEquals(2, results.settingCount)
    }

    @Test fun oldPagesLandOnTheirMergedRailPage() {
        val results = desktopSettingsSearch("skip", entries, destinations, titles)
        assertEquals(DesktopSettingsDestination.UpNextSkipping, results.groups.single().destination)
        // Every word must match, in any order.
        assertEquals(listOf("audio-lang"), desktopSettingsSearch("language audio", entries, destinations, titles).groups.single().entries.map { it.key })
    }

    @Test fun rowsOnPagesNotInTheRailAreLeftOut() {
        val shown = destinations - DesktopSettingsDestination.Subtitles
        assertTrue(desktopSettingsSearch("subtit", entries, shown, titles).isEmpty)
    }

    @Test fun addonsAreCountedSeparately() {
        val addon = ManagedAddon(
            manifestUrl = "https://example.test/manifest.json",
            manifest = AddonManifest(
                id = "subs", name = "OpenSubtitles v3", description = "Subtitle addon", version = "1",
                resources = emptyList(), types = emptyList(), transportUrl = "https://example.test",
            ),
        )
        val results = desktopSettingsSearch("subtit", entries, destinations, titles, listOf(addon))
        assertEquals(2, results.settingCount)
        assertEquals(listOf(addon), results.addons)
    }

    @Test fun suggestsCloseSpellingsOnlyWhenAWordIsUnknown() {
        val suggestions = settingsSearchSuggestions("subtile", entries, titles.values)
        assertEquals("subtitle", suggestions.first())
        assertTrue("subtitle size" in suggestions)
        assertTrue(settingsSearchSuggestions("subtit", entries, titles.values).isEmpty())
        assertTrue(settingsSearchSuggestions("zzzzzz", entries, titles.values).isEmpty())
    }
}
