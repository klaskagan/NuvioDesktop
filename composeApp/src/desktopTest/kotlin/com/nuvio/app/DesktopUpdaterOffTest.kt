package com.nuvio.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.core.build.AppFeaturePolicy
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.settings.desktop.DesktopOverviewLayoutRepository
import com.nuvio.app.features.updater.AppUpdate
import com.nuvio.app.features.updater.AppUpdaterController
import com.nuvio.app.features.updater.AppUpdaterPlatform
import com.nuvio.app.features.updater.UpdateChannel
import com.nuvio.app.features.updater.UpdatePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_overview_update_current
import nuvio.composeapp.generated.resources.updates_not_available
import org.jetbrains.compose.resources.getString
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * NUVIO-BUG-150: a fork build has no signed releases of its own, so the desktop updater is off.
 * It never asks GitHub for a release, never shows the banner and never downloads or runs an
 * installer, and Settings keeps no update rows that do nothing.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopUpdaterOffTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Reads profile settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    @Test fun aNormalForkBuildNeverAsksGitHubForAnUpdate() {
        requireIsolatedStorage()
        // Open the updater's stores while the isolated test storage is still selected.
        AppUpdaterPlatform.currentVersionName
        UpdatePreferences.shared.autoCheck.value
        val isolatedHome = System.getProperty("nuvio.test.isolatedHome")
        val bannerOptIn = System.getProperty("nuvio.test.updaterBanner")
        // The UI-test switch turns the updater off on its own, so drop it to see a normal launch.
        // This clears it for the whole JVM until the finally block: keep this test in its own class
        // (UI test classes run in their own JVMs), never beside tests that run in parallel threads.
        System.clearProperty("nuvio.test.isolatedHome")
        System.clearProperty("nuvio.test.updaterBanner")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        var fetches = 0
        try {
            assertFalse(AppFeaturePolicy.inAppUpdaterEnabled, "Settings and the palette offer update checks")
            assertFalse(AppUpdaterPlatform.isSupported, "The updater reports itself supported")
            val controller = AppUpdaterController(scope, fetchUpdate = { _: UpdateChannel ->
                fetches++
                Result.success(AppUpdate("99.0.0", "Fixture", "", null, "unused.dmg", "https://example.invalid/never", null))
            })
            controller.ensureAutoCheckStarted()
            controller.checkForUpdates(force = true, showNoUpdateFeedback = false)
            assertEquals(0, fetches, "The updater asked for a release")
            assertFalse(controller.uiState.value.showDialog, "The update banner is up")
        } finally {
            scope.cancel()
            isolatedHome?.let { System.setProperty("nuvio.test.isolatedHome", it) }
            bannerOptIn?.let { System.setProperty("nuvio.test.updaterBanner", it) }
        }
    }

    @Test fun settingsShowsNoUpdateRowsThatDoNothing() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        DesktopOverviewLayoutRepository.resetToDefault()
        val notAvailable = runBlocking { getString(Res.string.updates_not_available) }
        val upToDate = runBlocking { getString(Res.string.settings_overview_update_current) }
        setContent {
            AppEnvironment {
                MainAppContent(initialTab = AppScreenTab.Settings, ownsAppRuntime = false, showLaunchOverlay = false)
            }
        }
        settle()
        // The Overview's About tile says updates are off instead of a false "Up to date" with Check now.
        waitUntil(timeoutMillis = 10_000) {
            onAllNodes(hasTestTag("settings_overview_tile_About")).fetchSemanticsNodes().isNotEmpty()
        }
        val inAboutTile = hasAnyAncestor(hasTestTag("settings_overview_tile_About"))
        assertEquals(1, onAllNodes(hasText(notAvailable) and inAboutTile).fetchSemanticsNodes().size)
        assertEquals(0, onAllNodes(hasText(upToDate) and inAboutTile).fetchSemanticsNodes().size)

        onNodeWithTag("settings_overview_tile_About_title").performClick()
        settle()
        waitUntil(timeoutMillis = 10_000) { onAllNodes(hasTestTag("about_version")).fetchSemanticsNodes().isNotEmpty() }
        for (tag in listOf("about_check_updates", "about_channel", "about_auto_check", "about_test_banner")) {
            assertEquals(0, onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().size, "About still shows $tag")
        }
        // The page's "updates" search hit lands on a true line under the version.
        val inVersionRow = hasTestTag("about_version") or hasAnyAncestor(hasTestTag("about_version"))
        assertEquals(1, onAllNodes(hasText(notAvailable, substring = true) and inVersionRow, useUnmergedTree = true)
            .fetchSemanticsNodes().size, "About does not say updates are not available")
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(1_500)
        waitForIdle()
    }
}
