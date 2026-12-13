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

    /** NUVIO-BUG-99: a default created in Lithuanian is still a default in Russian and in English. */
    @Test
    fun aDefaultCreatedInLithuanianFollowsRussian() {
        val created = inLocale("lt") { SeasonalCollection.defaults() }
        assertEquals("Sezoninės", created.title)
        val shown = inLocale("ru") { SeasonalCollection.localizeDefaultTitles(created) }
        assertEquals("Сезонное", shown.title)
        SeasonalTheme.entries.forEach { theme ->
            val folder = shown.folders.first { it.seasonalThemeId == theme.id }
            assertEquals(inLocale("ru") { runBlocking { getString(theme.title) } }, folder.title)
        }
    }

    @Test
    fun aDefaultCreatedInLithuanianFollowsEnglish() {
        val created = inLocale("lt") { SeasonalCollection.defaults() }
        val shown = inLocale("en") { SeasonalCollection.localizeDefaultTitles(created) }
        assertEquals("Seasonal", shown.title)
        assertEquals(SeasonalCollection.ENGLISH_FOLDER_TITLES.getValue(theme.id), shown.folders.first { it.seasonalThemeId == theme.id }.title)
    }

    @Test
    fun aRenamedTitleIsKeptWhenTheLanguageChanges() {
        val created = inLocale("lt") { SeasonalCollection.defaults() }
        val renamed = created.copy(title = "Mano šventės")
        assertEquals("Mano šventės", inLocale("ru") { SeasonalCollection.localizeDefaultTitles(renamed) }.title)
    }

    /** The table must list every shipped translation: regenerate with scripts/i18n/gen-seasonal-default-titles.py. */
    @Test
    fun defaultTitleTableMatchesTheStringResources() {
        val keys = mapOf("collection" to "seasonal_collection_title") + SeasonalTheme.entries.associate { it.id to "seasonal_${it.id}" }
        val found = keys.keys.associateWith { mutableSetOf<String>() }
        val dir = generateSequence(java.io.File("").absoluteFile) { it.parentFile }
            .map { java.io.File(it, "composeApp/src/commonMain/composeResources") }.first { it.isDirectory || it.parentFile == null }
        dir.listFiles { f -> f.isDirectory && f.name.startsWith("values") }!!.flatMap { it.listFiles { f -> f.extension == "xml" }!!.toList() }.forEach { file ->
            val doc = javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
            val nodes = doc.getElementsByTagName("string")
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as org.w3c.dom.Element
                keys.entries.firstOrNull { it.value == el.getAttribute("name") }?.let {
                    found.getValue(it.key) += el.textContent.replace("\\'", "'")
                }
            }
        }
        assertEquals(found, SeasonalDefaultTitles.ALL)
    }
}
