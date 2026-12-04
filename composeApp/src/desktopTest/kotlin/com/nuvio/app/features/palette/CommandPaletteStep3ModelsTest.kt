package com.nuvio.app.features.palette

import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchTarget
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Step 3: actions, the empty field and recent picks (Command palette design "Palette · open", "Actions"). */
class CommandPaletteStep3ModelsTest {
    private fun cw(id: String, title: String = id, season: Int? = 2, episode: Int? = 3) = ContinueWatchingItem(
        parentMetaId = id, parentMetaType = "series", videoId = "$id:$season:$episode", title = title, subtitle = "",
        imageUrl = null, seasonNumber = season, episodeNumber = episode, resumePositionMs = 0L, durationMs = 0L, progressFraction = 0.5f,
    )
    private fun cwRow(id: String) = PaletteItem("cw:$id", id, PaletteGroup.ContinueWatching, PaletteTarget.Resume(cw(id)))
    private fun place(label: String) = PaletteItem("goto:$label", label, PaletteGroup.GoTo, PaletteTarget.Tab(AppScreenTab.Library))
    private fun action(label: String, action: PaletteAction, keywords: String = "") =
        PaletteItem("action:$label", label, PaletteGroup.Actions, PaletteTarget.Action(action), keywords = keywords)
    private val actions = listOf(
        action("Switch profile", PaletteAction.SwitchProfile),
        action("Check for updates", PaletteAction.CheckForUpdates),
        action("Enter full screen", PaletteAction.ToggleFullscreen, keywords = "fullscreen window"),
    )

    @Test fun theEmptyFieldListsTopThreeContinueWatchingRecentsAndSearchesWithTheLastQueryFirst() {
        val sections = buildPaletteEmptySections(
            scope = PaletteScope.All,
            continueWatching = (1..5).map { cwRow("s$it") },
            recents = (1..7).map { place("p$it").copy(group = PaletteGroup.Recent) },
            recentSearches = listOf("kurosawa", "The Bear", "dune", "alien"),
            lastQuery = "the bear",
            goTo = listOf(place("Library")),
        )
        assertEquals(listOf(PaletteGroup.ContinueWatching, PaletteGroup.Recent, PaletteGroup.RecentSearches), sections.map { it.group })
        assertEquals(3, sections[0].items.size)
        assertEquals(5, sections[1].items.size)
        // The last query leads, a search differing only in case is not repeated, at most 4 chips.
        assertEquals(listOf("the bear", "kurosawa", "dune", "alien"), sections[2].items.map { it.label })
        assertEquals(PaletteTarget.Query("the bear"), sections[2].items.first().target)
        assertEquals(sections[0].items.size + sections[1].items.size until sections.rows.size, sections.chipRange())
    }

    @Test fun aProfileWithNothingYetGetsTheGoToPlacesAndOtherScopesStartEmpty() {
        val goTo = listOf(place("Library"), PaletteItem("goto:f", "Netflix", PaletteGroup.GoTo, PaletteTarget.Folder("c", "f", "Netflix")))
        val sections = buildPaletteEmptySections(PaletteScope.All, emptyList(), emptyList(), emptyList(), null, goTo)
        assertEquals(listOf("Library"), sections.rows.map { it.label })
        assertTrue(buildPaletteEmptySections(PaletteScope.Movies, listOf(cwRow("a")), emptyList(), emptyList(), "x", goTo).isEmpty())
        assertNull(sections.chipRange())
    }

    @Test fun aGreaterThanSignShowsOnlyActionsAndFiltersThem() {
        val goTo = listOf(place("Profiles"))
        val all = buildPaletteSections(">", PaletteScope.All, goTo, emptyList(), actions = actions)
        assertEquals(listOf(PaletteGroup.Actions), all.map { it.group })
        assertEquals(3, all.rows.size)
        val profile = buildPaletteSections("> prof", PaletteScope.All, goTo, emptyList(), actions = actions)
        assertEquals(listOf("Switch profile"), profile.rows.map { it.label })
        assertTrue(buildPaletteSections(">", PaletteScope.Movies, goTo, emptyList(), actions = actions).isEmpty())
    }

    @Test fun actionsMatchLikeEverythingElseAndComeLast() {
        val sections = buildPaletteSections("full", PaletteScope.All, listOf(place("Fullness")), emptyList(), actions = actions)
        assertEquals(listOf(PaletteGroup.TopHit, PaletteGroup.Actions), sections.map { it.group })
        // Found by its other words too.
        val window = buildPaletteSections("window", PaletteScope.All, emptyList(), emptyList(), actions = actions)
        assertEquals(listOf("Enter full screen"), window.rows.map { it.label })
        // Only All lists actions.
        assertTrue(buildPaletteSections("full", PaletteScope.Settings, emptyList(), emptyList(), actions = actions).isEmpty())
    }

    @Test fun onlyTitlesInContinueWatchingGetResume() {
        val bear = MetaPreview(id = "bear", type = "series", name = "The Bear").toPaletteItem("Film", "Series")
        val pitt = MetaPreview(id = "pitt", type = "series", name = "The Pitt").toPaletteItem("Film", "Series")
        val marked = listOf(bear, pitt).withContinueWatching(listOf(cw("bear", season = 3, episode = 2)), "in Continue watching") { "Resume S${it.seasonNumber} E${it.episodeNumber}" }
        assertEquals("Series · in Continue watching", marked[0].subtitle)
        assertEquals("Resume S3 E2", marked[0].resumeLabel)
        assertEquals("bear", marked[0].resume?.parentMetaId)
        assertEquals(pitt, marked[1])
    }

    @Test fun recentPicksKeepTheLastFiveNewestFirstAndRunAgain() {
        val title = MetaPreview(id = "tt1", type = "movie", name = "Dune", poster = "p.jpg", releaseInfo = "2021").toPaletteItem("Film", "Series")
        val page = PaletteItem("rail:Subtitles", "Subtitles", PaletteGroup.Settings, PaletteTarget.SettingsRailPage(SettingsPage.PlaybackSubtitles))
        val setting = PaletteItem("setting:x", "Preferred Language", PaletteGroup.Settings, PaletteTarget.Setting(SettingsSearchTarget.Page(SettingsPage.PlaybackSubtitles)))
        val restoredTitle = title.toRecentPick()!!.target() as PaletteTarget.Title
        assertEquals(listOf("tt1", "movie", "Dune", "p.jpg", "2021"), restoredTitle.meta.let { listOf(it.id, it.type, it.name, it.poster, it.releaseInfo) })
        assertEquals(page.target, page.toRecentPick()!!.target())
        assertEquals(setting.target, setting.toRecentPick()!!.target())
        // Actions, Resume, chips and the profile switcher are never recent picks.
        assertNull(actions[0].toRecentPick())
        assertNull(cwRow("a").toRecentPick())
        assertNull(PaletteItem("s", "x", PaletteGroup.Settings, PaletteTarget.Setting(SettingsSearchTarget.SwitchProfile)).toRecentPick())

        var picks = emptyList<PaletteRecentPick>()
        (1..6).forEach { picks = picks.withPick(place("p$it").toRecentPick()!!) }
        picks = picks.withPick(place("p3").toRecentPick()!!)
        assertEquals(listOf("p3", "p6", "p5", "p4", "p2"), picks.map { it.label })
    }
}
