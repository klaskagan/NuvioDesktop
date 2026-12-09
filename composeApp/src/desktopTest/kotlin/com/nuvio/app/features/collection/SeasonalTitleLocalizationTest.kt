package com.nuvio.app.features.collection

import com.nuvio.app.features.home.SeasonalTheme
import kotlinx.coroutines.runBlocking
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.seasonal_collection_title
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-99: titles still at their English default follow the app language, renamed ones are kept. */
class SeasonalTitleLocalizationTest {
    private val theme = SeasonalTheme.entries.first()

    private fun collection(title: String, folderTitle: String) = Collection(
        SeasonalCollection.ID, title,
        folders = listOf(CollectionFolder(id = SeasonalCollection.folderId(theme), title = folderTitle, seasonalThemeId = theme.id)),
    )

    private fun <T> inLocale(tag: String, block: () -> T): T {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(tag))
        return try { block() } finally { Locale.setDefault(previous) }
    }

    @Test
    fun englishDefaultsMatchTheEnglishStrings() = inLocale("en") {
        assertEquals(runBlocking { getString(Res.string.seasonal_collection_title) }, SeasonalCollection.ENGLISH_TITLE)
        assertEquals(SeasonalTheme.entries.map { it.id }.toSet(), SeasonalCollection.ENGLISH_FOLDER_TITLES.keys)
        SeasonalTheme.entries.forEach { theme ->
            assertEquals(runBlocking { getString(theme.title) }, SeasonalCollection.ENGLISH_FOLDER_TITLES[theme.id])
        }
    }

    @Test
    fun englishDefaultsFollowTheCurrentLanguage() = inLocale("ru") {
        val result = SeasonalCollection.localizeDefaultTitles(
            collection("Seasonal", SeasonalCollection.ENGLISH_FOLDER_TITLES.getValue(theme.id)),
        )
        assertEquals("Сезонное", result.title)
        assertEquals(runBlocking { getString(theme.title) }, result.folders.single().title)
    }

    @Test
    fun aRenamedTitleIsKept() = inLocale("ru") {
        val result = SeasonalCollection.localizeDefaultTitles(collection("My holidays", "Family picks"))
        assertEquals("My holidays", result.title)
        assertEquals("Family picks", result.folders.single().title)
    }

    @Test
    fun translatedDefaultsAreStoredInEnglish() = inLocale("ru") {
        val shown = SeasonalCollection.localizeDefaultTitles(
            collection("Seasonal", SeasonalCollection.ENGLISH_FOLDER_TITLES.getValue(theme.id)),
        )
        val stored = SeasonalCollection.storedDefaultTitles(shown)
        assertEquals("Seasonal", stored.title)
        assertEquals(SeasonalCollection.ENGLISH_FOLDER_TITLES.getValue(theme.id), stored.folders.single().title)
        val renamed = SeasonalCollection.storedDefaultTitles(collection("My holidays", "Family picks"))
        assertEquals("My holidays", renamed.title)
        assertEquals("Family picks", renamed.folders.single().title)
    }
}
