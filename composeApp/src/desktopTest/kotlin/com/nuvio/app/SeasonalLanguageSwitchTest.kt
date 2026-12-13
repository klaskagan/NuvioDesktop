package com.nuvio.app

import androidx.compose.ui.test.*
import com.nuvio.app.features.collection.CollectionRepository
import com.nuvio.app.features.collection.CollectionStorage
import com.nuvio.app.features.collection.SeasonalCollection
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.SeasonalTheme
import com.nuvio.app.features.settings.AppLanguage
import com.nuvio.app.features.settings.ThemeSettingsRepository
import com.nuvio.app.navigation.CollectionsRoute
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals

/**
 * NUVIO-BUG-131: Seasonal and its season folders follow a language switch in the running app, on
 * Settings › Your collections, without a restart. Nothing is saved or synced and Home rows stay put.
 */
@OptIn(ExperimentalTestApi::class)
class SeasonalLanguageSwitchTest {
    @Test fun seasonalTitlesFollowALanguageSwitchWithoutARestart() = runDesktopComposeUiTest(width = 1440, height = 1000) {
        assumeTrue("Run with -I scripts/desktop-ui-tests.init.gradle", System.getProperty("nuvio.test.isolatedHome") == "true")
        ThemeSettingsRepository.ensureLoaded()
        val previousLanguage = ThemeSettingsRepository.selectedAppLanguage.value
        try {
            // Started in Lithuanian: the seeded Seasonal collection reads Sezoninės.
            ThemeSettingsRepository.setAppLanguage(AppLanguage.LITHUANIAN)
            CollectionRepository.clearLocalState()
            CollectionStorage.savePayload("[]")
            CollectionStorage.saveSeasonalSeedVersion(0)
            CollectionRepository.initialize()
            runBlocking { HomeCatalogSettingsRepository.syncCollections(CollectionRepository.collections.value, addons = emptyList()) }
            val homeOrder = HomeCatalogSettingsRepository.uiState.value.items.map { it.key }
            val stored = CollectionStorage.loadPayload()

            setContent { AppEnvironment { MainAppContent(initialRoute = CollectionsRoute(), ownsAppRuntime = false, showLaunchOverlay = false) } }
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Sezoninės").fetchSemanticsNodes().isNotEmpty() }

            // The language picker's own call, while the page is open.
            ThemeSettingsRepository.setAppLanguage(AppLanguage.RUSSIAN)
            waitUntil(timeoutMillis = 5_000) { onAllNodesWithText("Сезонное").fetchSemanticsNodes().isNotEmpty() }
            onAllNodesWithText("Sezoninės").assertCountEquals(0)

            val seasonal = CollectionRepository.getCollection(SeasonalCollection.ID)!!
            assertEquals("Сезонное", seasonal.title)
            val halloween = seasonal.folders.first { it.seasonalThemeId == SeasonalTheme.HALLOWEEN.id }
            assertEquals(runBlocking { getString(SeasonalTheme.HALLOWEEN.title) }, halloween.title)

            // Display only: storage keeps the English defaults, so nothing is pushed, and Home keeps its rows.
            assertEquals(stored, CollectionStorage.loadPayload())
            runBlocking { HomeCatalogSettingsRepository.syncCollections(CollectionRepository.collections.value, addons = emptyList()) }
            assertEquals(homeOrder, HomeCatalogSettingsRepository.uiState.value.items.map { it.key })
            assertEquals(
                "Сезонное",
                HomeCatalogSettingsRepository.uiState.value.items.first { it.key == SeasonalCollection.HOME_KEY }.defaultTitle,
            )
        } finally {
            ThemeSettingsRepository.setAppLanguage(previousLanguage)
            CollectionRepository.clearLocalState()
            HomeCatalogSettingsRepository.clearLocalState()
        }
    }
}
