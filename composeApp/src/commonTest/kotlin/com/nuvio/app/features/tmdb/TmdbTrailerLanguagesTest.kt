package com.nuvio.app.features.tmdb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TmdbTrailerLanguagesTest {
    @Test
    fun `preferred and second audio languages lead in that order`() {
        assertEquals(listOf("ru", "en"), trailerAudioLanguages("ru", "en", deviceLanguages = listOf("lt-LT")))
        assertEquals(listOf("pt"), trailerAudioLanguages("pt-BR", null, deviceLanguages = emptyList()))
    }

    @Test
    fun `device language stands in for the device option`() {
        assertEquals(listOf("ru", "en"), trailerAudioLanguages("device", "en", deviceLanguages = listOf("ru-RU")))
        assertEquals(listOf("en"), trailerAudioLanguages("device", "en", deviceLanguages = listOf("en-US")))
    }

    @Test
    fun `default and original name no trailer language`() {
        assertEquals(emptyList(), trailerAudioLanguages("default", null, deviceLanguages = listOf("ru-RU")))
        assertEquals(listOf("en"), trailerAudioLanguages("original", "en", deviceLanguages = listOf("ru-RU")))
        assertEquals(emptyList(), trailerAudioLanguages("original", "none", deviceLanguages = listOf("ru-RU")))
    }

    @Test
    fun `russian audio asks TMDB for russian videos beside the english metadata language`() {
        assertEquals("ru,en", trailerVideoLanguages(listOf("ru", "en"), tmdbLanguage = "en"))
        assertEquals("ru,en", trailerVideoLanguages(listOf("ru"), tmdbLanguage = "en-US"))
    }

    @Test
    fun `no extra video languages when audio matches the metadata language`() {
        assertNull(trailerVideoLanguages(listOf("en"), tmdbLanguage = "en-US"))
        assertNull(trailerVideoLanguages(emptyList(), tmdbLanguage = "ru"))
    }

    @Test
    fun `a video ranks by its place among the audio languages`() {
        assertEquals(0, trailerAudioLanguageRank("ru", listOf("ru", "en")))
        assertEquals(1, trailerAudioLanguageRank(" EN ", listOf("ru", "en")))
        assertNull(trailerAudioLanguageRank("de", listOf("ru", "en")))
        assertNull(trailerAudioLanguageRank(null, listOf("ru", "en")))
    }
}
