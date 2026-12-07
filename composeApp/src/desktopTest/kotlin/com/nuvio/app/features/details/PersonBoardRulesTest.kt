package com.nuvio.app.features.details

import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.PosterInlineAnchor
import com.nuvio.app.features.home.components.posterInlineAnchor
import kotlin.test.Test
import com.nuvio.app.core.format.formatReleaseDate
import com.nuvio.app.core.format.formatReleaseDateForDisplay
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PersonBoardRulesTest {
    @Test fun gridCardsGrowAwayFromTheEdges() {
        // Ten to a row: the first grows right, the last left, the rest from the centre.
        assertEquals(PosterInlineAnchor.Start, posterInlineAnchor(0, 10))
        assertEquals(PosterInlineAnchor.Center, posterInlineAnchor(4, 10))
        assertEquals(PosterInlineAnchor.End, posterInlineAnchor(9, 10))
        assertEquals(PosterInlineAnchor.Start, posterInlineAnchor(10, 10))
        assertEquals(PosterInlineAnchor.Start, posterInlineAnchor(3, 1))
    }

    @Test fun theHeroAsksForTheLargerBackdrop() {
        // Card-sized w780 banners looked soft across the full-width hero.
        assertEquals("https://image.tmdb.org/t/p/w1280/x.jpg", personBackdropFullSize("https://image.tmdb.org/t/p/w780/x.jpg"))
        assertEquals("https://example.com/w780/x.jpg", personBackdropFullSize("https://example.com/w780/x.jpg"))
    }

    @Test fun taggedImagesFindTheirTitleByIdThenByName() {
        val film = MetaPreview("tmdb:11", "movie", "Star Wars")
        val show = MetaPreview("tmdb:22", "series", "Brothers")
        val person = PersonDetail(
            tmdbId = 1, name = "N", biography = null, birthday = null, deathday = null, placeOfBirth = null, profilePhoto = null, knownFor = null,
            movieCredits = listOf(film), tvCredits = listOf(show),
            taggedImages = listOf(
                PersonTaggedImage("a", "a", "Star Wars: Episode I", mediaKey = "movie:tmdb:11", aspectRatio = 1.7f),
                PersonTaggedImage("b", "b", "Brothers", aspectRatio = 1.7f),
                PersonTaggedImage("c", "c", "Someone Else's Film", mediaKey = "movie:tmdb:99", aspectRatio = 1.7f),
            ),
        )
        assertEquals(mapOf("a" to film, "b" to show), personTaggedImageTitles(person))
    }

    @Test fun birthAndDeathDatesUseTheLocaleDateFormat() {
        // They showed "сент. 12, 1990" in Russian: English word order with a translated month.
        assertEquals(formatReleaseDateForDisplay("1990-09-12"), formatDateForDisplay("1990-09-12"))
        assertEquals("12 сентября 1990", formatReleaseDate("1990-09-12", includeYear = true, localeTag = "ru"))
        assertNull(formatDateForDisplay("1990"))
        assertNull(formatDateForDisplay("1990-13-01"))
    }
}
