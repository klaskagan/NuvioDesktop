package com.nuvio.app.features.palette

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.library.LibraryItem
import com.nuvio.app.features.watched.watchedItemKeys
import com.nuvio.app.features.watchprogress.ContinueWatchingItem
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Surprise me: which saved titles it can land on, how it picks, and how the palette finds its row. */
class PaletteSurpriseTest {
    private val today = "2026-12-13"

    private fun saved(id: String, type: String = "movie", release: String? = "2020") =
        LibraryItem(id = id, type = type, name = id, releaseInfo = release, savedAtEpochMs = 0L)

    private fun started(id: String) = ContinueWatchingItem(
        parentMetaId = id, parentMetaType = "movie", videoId = id, title = id, subtitle = "", imageUrl = null,
        seasonNumber = null, episodeNumber = null, resumePositionMs = 60_000L, durationMs = 600_000L, progressFraction = 0.1f,
    )

    private fun pool(
        items: List<LibraryItem>,
        continueWatching: List<ContinueWatchingItem> = emptyList(),
        watched: Set<String> = emptySet(),
        fullyWatchedSeries: Set<String> = emptySet(),
    ) = surprisePool(items, continueWatching, watched, fullyWatchedSeries, today).map { it.id }

    @Test fun watchedStartedAndUnreleasedTitlesAreLeftOut() {
        val items = listOf(
            saved("fresh-film"),
            saved("watched-film"),
            saved("started-film"),
            saved("next-year", release = "2027"),
            saved("next-week", release = "2026-12-20"),
            saved("fresh-show", type = "series"),
            saved("finished-show", type = "series"),
            // The same title saved twice counts once.
            saved("fresh-film"),
        )
        val ids = pool(
            items,
            continueWatching = listOf(started("started-film")),
            watched = watchedItemKeys("movie", "watched-film"),
            fullyWatchedSeries = watchedItemKeys("series", "finished-show"),
        )
        assertEquals(listOf("fresh-film", "fresh-show"), ids)
    }

    @Test fun whenEverythingIsWatchedTheReleasedTitlesAreInAgain() {
        val items = listOf(saved("a"), saved("b"), saved("later", release = "2027"))
        val ids = pool(items, watched = watchedItemKeys("movie", "a") + watchedItemKeys("movie", "b"))
        assertEquals(listOf("a", "b"), ids)
        assertTrue(pool(listOf(saved("later", release = "2027"))).isEmpty())
        assertTrue(pool(emptyList()).isEmpty())
    }

    @Test fun everyTitleHasItsTurnBeforeOneComesRoundAgain() {
        val titles = (1..6).map { MetaPreview(id = "t$it", type = "movie", name = "t$it") }
        repeat(20) { seed ->
            val picker = SurprisePicker(Random(seed))
            val firstRound = List(titles.size) { picker.pick(titles)!!.id }
            assertEquals(titles.map { it.id }.toSet(), firstRound.toSet(), "seed $seed")
            // The next round never opens on the title just shown.
            assertNotEquals(firstRound.last(), picker.pick(titles)!!.id, "seed $seed")
        }
    }

    @Test fun aLoneTitleStillAnswersAndAnEmptyListDoesNot() {
        val picker = SurprisePicker(Random(1))
        val only = listOf(MetaPreview(id = "only", type = "movie", name = "Only"))
        assertEquals("only", picker.pick(only)?.id)
        assertEquals("only", picker.pick(only)?.id)
        assertNull(picker.pick(emptyList()))
    }

    @Test fun aTitleSavedLaterJoinsTheRoundInProgress() {
        val picker = SurprisePicker(Random(3))
        val a = MetaPreview(id = "a", type = "movie", name = "a")
        val b = MetaPreview(id = "b", type = "movie", name = "b")
        assertEquals("a", picker.pick(listOf(a))?.id)
        // "a" was shown, so the newcomer is the only title left in this round.
        assertEquals("b", picker.pick(listOf(a, b))?.id)
    }

    @Test fun anotherProfileStartsItsOwnRound() {
        val picker = SurprisePicker(Random(5))
        val a = MetaPreview(id = "a", type = "movie", name = "a")
        val b = MetaPreview(id = "b", type = "movie", name = "b")
        assertEquals("a", picker.pick(listOf(a), profileId = 1)?.id)
        // Profile 2 was never shown "a", so its round is not down to "b" alone.
        val first = List(40) { SurprisePicker(Random(it)).apply { pick(listOf(a), profileId = 1) }.pick(listOf(a, b), profileId = 2)!!.id }
        assertEquals(setOf("a", "b"), first.toSet())
    }

    @Test fun theRowNamesItsListAndIsAbsentWithNothingToLandOn() {
        val pool = listOf(MetaPreview(id = "a", type = "movie", name = "a"))
        assertNull(surpriseActionItem(emptyList(), "Surprise me", "Opens a random title you saved", "Watchlist"))
        val named = surpriseActionItem(pool, "Surprise me", "Opens a random title you saved", "Watchlist")!!
        assertEquals("Opens a random title you saved · Watchlist", named.subtitle)
        assertEquals(PaletteTarget.Surprise(pool), named.target)
        assertEquals(PaletteGroup.Actions, named.group)
        // Nuvio's own library has no list name.
        assertEquals("Opens a random title you saved", surpriseActionItem(pool, "Surprise me", "Opens a random title you saved", null)!!.subtitle)
        assertEquals("Opens a random title you saved", surpriseActionItem(pool, "Surprise me", "Opens a random title you saved", " ")!!.subtitle)
    }

    @Test fun thePaletteFindsTheRowByItsNameAndByWhatItDoes() {
        val row = surpriseActionItem(listOf(MetaPreview(id = "a", type = "movie", name = "a")), "Surprise me", "Opens a random title you saved", null)!!
        val actions = listOf(
            row,
            PaletteItem("action:switch-profile", "Switch profile", PaletteGroup.Actions, PaletteTarget.Action(PaletteAction.SwitchProfile)),
        )
        fun found(query: String) = buildPaletteSections(query, PaletteScope.All, emptyList(), emptyList(), actions = actions).rows.map { it.key }
        assertEquals(listOf("action:surprise"), found("surprise"))
        assertEquals(listOf("action:surprise"), found("random"))
        assertEquals(listOf("action:surprise"), found("what to watch"))
        assertEquals(listOf("action:surprise", "action:switch-profile"), found(">"))
        // It runs at once and is never kept as a recent pick: the next run should land elsewhere.
        assertNull(row.toRecentPick())
    }
}
