package com.nuvio.app.core.i18n

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Genres, a title's kind and a person's department arrive in English from addons and TMDB. In
 * Russian, Search's top result read "Movie · Comedy, Drama · 1h33min" and people read "Acting".
 */
class MediaLabelsLocaleTest {
    private fun inLocale(tag: String, block: () -> Unit) {
        val original = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(tag))
        try {
            block()
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun metadataWordsFollowTheAppLanguage() {
        inLocale("ru") {
            assertEquals("Драма", genreDisplayName("Drama"))
            assertEquals("Драма", genreDisplayName(" drama "))
            assertEquals("Фильм", typeSingularLabel("movie"))
            assertEquals("Сериал", typeSingularLabel("series"))
            assertEquals("Актёр", departmentDisplayName("Acting"))
        }
        inLocale("lt") { assertEquals("Serialas", typeSingularLabel("tv")) }
        inLocale("en") {
            assertEquals("Drama", genreDisplayName("Drama"))
            assertEquals("Series", typeSingularLabel("series"))
        }
    }

    @Test
    fun unknownWordsStayAsTheyCame() {
        inLocale("ru") {
            assertEquals("Anime Isekai", genreDisplayName("Anime Isekai"))
            assertEquals("Channel", typeSingularLabel("channel"))
            assertEquals("Stunts", departmentDisplayName("Stunts"))
        }
    }
}
