package com.nuvio.app.features.palette

import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchTarget
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

/** A setting hit lands on its row: the row and section survive as a recent pick, and older picks still load. */
class PaletteSettingRowRecentsTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun aSettingPickKeepsItsRowAndSection() {
        val target = PaletteTarget.Setting(SettingsSearchTarget.Page(SettingsPage.PlaybackUpNext), row = "Anime Skip", section = "Skipping")
        val item = PaletteItem("setting:playback-anime-skip", "Anime Skip", PaletteGroup.Settings, target)
        val saved = json.encodeToString(listOf(item.toRecentPick()!!))
        val restored = json.decodeFromString<List<PaletteRecentPick>>(saved).single().target()
        assertEquals(target, restored)
    }

    @Test fun aRecentSavedBeforeRowsWereKeptStillLoadsAndJustOpensThePage() {
        // As PaletteRecentsRepository stored a setting pick before rows were kept.
        val old = """[{"key":"setting:subtitles-x","kind":"setting","label":"Preferred Language","subtitle":"Watch › Subtitles","id":"PlaybackSubtitles"}]"""
        val restored = json.decodeFromString<List<PaletteRecentPick>>(old).single().target()
        assertEquals(PaletteTarget.Setting(SettingsSearchTarget.Page(SettingsPage.PlaybackSubtitles)), restored)
        assertEquals("", (restored as PaletteTarget.Setting).row)
    }
}
