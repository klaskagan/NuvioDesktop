package com.nuvio.app.features.go3

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class Go3TitleMatcherTest {
    private fun title(id: Long, original: String, year: Int?, series: Boolean = false, local: String = "", minutes: Int? = null) =
        Go3Title(id, series, "slug-$id", local, original, year, minutes?.times(60))

    private fun film(name: String, year: Int?, runtime: Int? = null) =
        Go3TitleRequest(series = false, name = name, year = year, runtimeMinutes = runtime, season = null, episode = null)

    @Test
    fun aRemakeIsToldApartByItsYear() {
        val titles = listOf(title(1, "Halloween", 1978), title(2, "Halloween", 2007), title(3, "Halloween", 2018))
        assertEquals(2L, Go3TitleMatcher.match(film("Halloween", 2007), titles)?.id)
        assertEquals(3L, Go3TitleMatcher.match(film("Halloween", 2019), titles)?.id)
        assertNull(Go3TitleMatcher.match(film("Halloween", 1995), titles))
    }

    @Test
    fun spellingDifferencesDoNotMatter() {
        val titles = listOf(
            title(1, "Someone Like You (2024)", 2024),
            title(2, "Dr. Seuss' Horton Hears a Who!", 2008),
            title(3, "Eastbound & Down", 2009, series = true),
            title(4, "Amélie", 2001),
        )
        assertEquals(1L, Go3TitleMatcher.match(film("Someone Like You", 2024), titles)?.id)
        assertEquals(2L, Go3TitleMatcher.match(film("Dr Seuss Horton Hears a Who", 2008), titles)?.id)
        assertEquals(4L, Go3TitleMatcher.match(film("Amelie", 2001), titles)?.id)
        val series = Go3TitleRequest(true, "Eastbound and Down", 2009, null, 1, 1)
        assertEquals(3L, Go3TitleMatcher.match(series, titles)?.id)
    }

    @Test
    fun aFilmNeverMatchesASeriesOfTheSameName() {
        val titles = listOf(title(1, "Fargo", 2014, series = true))
        assertNull(Go3TitleMatcher.match(film("Fargo", 1996), titles))
    }

    @Test
    fun theLocalTitleMatchesToo() {
        assertEquals(7L, Go3TitleMatcher.match(film("Helovinas", 2007), listOf(title(7, "Halloween", 2007, local = "Helovinas")))?.id)
    }

    @Test
    fun aSeriesDatedByALaterSeasonStillMatchesWhenItIsTheOnlyOne() {
        val titles = listOf(title(1, "The Lazarus Project", 2025, series = true))
        assertEquals(1L, Go3TitleMatcher.match(Go3TitleRequest(true, "The Lazarus Project", 2022, null, 1, 1), titles)?.id)
    }

    @Test
    fun runtimeBreaksATieBetweenSameYearFilms() {
        val titles = listOf(title(1, "Twin", 2020, minutes = 88), title(2, "Twin", 2020, minutes = 131))
        assertEquals(2L, Go3TitleMatcher.match(film("Twin", 2020, runtime = 130), titles)?.id)
    }
}
