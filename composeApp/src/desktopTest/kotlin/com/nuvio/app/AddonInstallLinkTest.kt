package com.nuvio.app

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.core.deeplink.handleAppUrl
import com.nuvio.app.features.addons.AddonRepository
import com.nuvio.app.features.addons.AddonStorage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-147: a `stremio://` or `nuvio://<host>/…` addon link opens a confirmation with the
 * fetched manifest. Nothing is installed, stored or synced until Install is pressed: Esc, Cancel and
 * a failed manifest's Close install nothing. A second link replaces the first, and a late answer for
 * a replaced or dismissed link never brings it back.
 */
@OptIn(ExperimentalTestApi::class)
class AddonInstallLinkTest {
    private val slowUrl = "https://slow-link.example/manifest.json"
    private val fixtureUrl = "https://addon-link.example/manifest.json"
    private val brokenUrl = "https://broken-link.example/manifest.json"

    private fun manifestJson(id: String, name: String) =
        """{"id":"$id","name":"$name","version":"1.0.0","description":"Isolated UI test addon",""" +
            """"resources":["catalog","stream"],"types":["movie","series"],"catalogs":[]}"""

    @Test fun addonLinkAsksBeforeInstallingAndInstallsOnlyOnInstall() = runDesktopComposeUiTest(width = 1360, height = 900) {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        assertEquals("com.nuvio.app.core.storage.IsolatedPreferencesFactory", System.getProperty("java.util.prefs.PreferencesFactory"))
        val previousFetcher = AddonRepository.manifestTextFetcher
        // The slow manifest answers only when released, and answers even after its link was replaced
        // or dismissed (NonCancellable), so the test sees what a late answer does.
        var slowGate = CompletableDeferred<Unit>()
        var slowDone = CompletableDeferred<Unit>()
        AddonRepository.clearLocalState()
        AddonRepository.manifestTextFetcher = { url ->
            when (url) {
                slowUrl -> {
                    val gate = slowGate
                    val done = slowDone
                    withContext(NonCancellable) {
                        gate.await()
                        done.complete(Unit)
                    }
                    manifestJson("slow-fixture", "Slow fixture")
                }
                fixtureUrl -> manifestJson("link-fixture", "Link fixture")
                brokenUrl -> throw IllegalStateException("Fixture manifest is unavailable")
                else -> error("Unexpected manifest request: $url")
            }
        }
        fun releaseSlowAnswer() {
            val done = slowDone
            slowGate.complete(Unit)
            waitUntil(timeoutMillis = 15_000) { done.isCompleted }
            waitForIdle()
            slowGate = CompletableDeferred()
            slowDone = CompletableDeferred()
        }
        fun dialogShown() = onAllNodesWithTag("addon_link_dialog").fetchSemanticsNodes().isNotEmpty()
        fun installedUrls() = AddonRepository.uiState.value.addons.map { it.manifestUrl }
        fun storedUrls() = AddonStorage.loadInstalledAddonUrls(currentProfileId())
        fun assertNothingInstalled(step: String) {
            assertEquals(emptyList(), installedUrls(), "$step: no addon in the list")
            assertEquals(emptyList(), storedUrls(), "$step: nothing saved")
            assertTrue(pushJobs().isEmpty(), "$step: nothing synced to the account")
        }
        try {
            setContent { AppEnvironment { MainAppContent(showLaunchOverlay = false) } }
            waitForIdle()

            // An addon link opens the confirmation with the fetched manifest. Nothing is installed.
            handleAppUrl("nuvio://addon-link.example/manifest.json")
            waitUntil(timeoutMillis = 15_000) { dialogShown() || installedUrls().isNotEmpty() }
            assertNothingInstalled("link opened")
            assertTrue(dialogShown(), "An addon link must ask before installing")
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithText("Link fixture", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("addon_link_host").assertExists()
            onNodeWithText(fixtureUrl).assertExists()
            assertNothingInstalled("preview")

            // Esc (the window's Esc dispatcher, as DesktopKeyboardShortcutHost runs it) closes it and installs nothing.
            assertTrue(runOnIdle { AppKeyboardShortcuts.overlayEscape?.invoke() } == true, "The dialog claims Esc")
            waitUntil(timeoutMillis = 15_000) { !dialogShown() }
            assertNothingInstalled("after Esc")

            // Cancel closes it and installs nothing.
            handleAppUrl("nuvio://addon-link.example/manifest.json")
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithText("Link fixture", substring = true).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("addon_link_cancel").performClick()
            waitUntil(timeoutMillis = 15_000) { !dialogShown() }
            assertNothingInstalled("after Cancel")

            // A manifest that can't be fetched shows the failure with Close, and installs nothing.
            handleAppUrl("stremio://broken-link.example/manifest.json")
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithText("Install Failed").fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("addon_link_install").assertDoesNotExist()
            onNodeWithTag("addon_link_cancel").performClick()
            waitUntil(timeoutMillis = 15_000) { !dialogShown() }
            assertNothingInstalled("after a failed manifest")

            // Dismissed while loading: the late answer never brings the dialog back.
            handleAppUrl("stremio://slow-link.example/manifest.json")
            waitUntil(timeoutMillis = 15_000) { dialogShown() }
            onNodeWithTag("addon_link_install").assertIsNotEnabled()
            assertNothingInstalled("loading")
            onNodeWithTag("addon_link_cancel").performClick()
            waitUntil(timeoutMillis = 15_000) { !dialogShown() }
            releaseSlowAnswer()
            assertTrue(!dialogShown(), "A dismissed link's late answer must not reopen the dialog")
            assertNothingInstalled("late answer after dismiss")

            // A second link while the first loads replaces it. The first one's late answer changes nothing.
            handleAppUrl("stremio://slow-link.example/manifest.json")
            waitUntil(timeoutMillis = 15_000) { dialogShown() }
            handleAppUrl("nuvio://addon-link.example/manifest.json")
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithText("Link fixture", substring = true).fetchSemanticsNodes().isNotEmpty() }
            releaseSlowAnswer()
            assertTrue(onAllNodesWithText("Slow fixture", substring = true).fetchSemanticsNodes().isEmpty())
            assertTrue(onAllNodesWithText("Link fixture", substring = true).fetchSemanticsNodes().isNotEmpty())
            assertNothingInstalled("before Install")

            // Install installs the shown addon and saves it.
            onNodeWithTag("addon_link_install").assertIsEnabled().performClick()
            waitUntil(timeoutMillis = 15_000) { installedUrls().isNotEmpty() }
            assertEquals(listOf(fixtureUrl), installedUrls())
            assertEquals(listOf(fixtureUrl), storedUrls())
            waitUntil(timeoutMillis = 15_000) { !dialogShown() }

            // A link that leads away from the Addons page drops a pending confirmation: coming back to
            // Settings → Addons later never shows the old addon again.
            handleAppUrl("stremio://slow-link.example/manifest.json")
            waitUntil(timeoutMillis = 15_000) { dialogShown() }
            handleAppUrl("nuvio://downloads")
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("addons_url_field").fetchSemanticsNodes().isEmpty() }
            releaseSlowAnswer()
            onNodeWithContentDescription("Settings").performClick()
            waitForIdle()
            if (onAllNodesWithTag("addons_url_field").fetchSemanticsNodes().isEmpty()) {
                onNodeWithTag("settings_rail_Addons").performScrollTo().performClick()
            }
            waitUntil(timeoutMillis = 15_000) { onAllNodesWithTag("addons_url_field").fetchSemanticsNodes().isNotEmpty() }
            waitForIdle()
            assertTrue(!dialogShown(), "A confirmation left behind must not come back when Addons opens again")
            assertEquals(listOf(fixtureUrl), installedUrls())
        } finally {
            AddonRepository.manifestTextFetcher = previousFetcher
            AddonRepository.clearLocalState()
        }
    }

    private fun currentProfileId(): Int =
        AddonRepository.javaClass.getDeclaredField("currentProfileId").apply { isAccessible = true }.getInt(AddonRepository)

    @Suppress("UNCHECKED_CAST")
    private fun pushJobs(): Map<Int, Job> =
        AddonRepository.javaClass.getDeclaredField("pushJobsByProfile").apply { isAccessible = true }.get(AddonRepository) as Map<Int, Job>
}
