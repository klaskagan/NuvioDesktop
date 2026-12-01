package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.settings.desktop.DesktopAboutSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopAdvancedSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopNotificationsSettingsPage
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Settings → System in the desktop redesign (design doc Pages → System): Notifications, Advanced
 * and About drawn to their frames. Writes PNGs to build/reports/settings-system-frames.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopSystemPagesTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Reads notification and diagnostics settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    private fun SkikoComposeUiTest.show(page: @Composable () -> Unit) {
        setContent { AppEnvironment { page() } }
        settle()
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.capture(name: String) {
        settle()
        val directory = File("build/reports/settings-system-frames").apply { mkdirs() }
        onAllNodes(isRoot()).fetchSemanticsNodes().indices.forEach { i ->
            val suffix = if (i == 0) "" else "-dialog$i"
            ImageIO.write(onAllNodes(isRoot())[i].captureToImage().toAwtImage(), "png", File(directory, "$name$suffix.png"))
        }
    }

    private fun SkikoComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test fun notificationsShowAlertsScheduledAndTest() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { DesktopNotificationsSettingsPage(eyebrow = "System", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
        assertEquals(1, count("notifications_enabled"))
        assertEquals(1, count("notifications_scheduled"))
        assertEquals(1, count("notifications_test_button"))
        capture("notifications")
    }

    @Test fun advancedKeepsItsRowsInOneGroupAndCrashReportsConfirm() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { DesktopAdvancedSettingsPage(eyebrow = "System", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
        assertEquals(1, count("settings_section_advanced"))
        assertEquals(1, count("advanced_clear_cw_button"))
        capture("advanced")
        if (SentrySettingsRepository.isSupported) {
            val before = SentrySettingsRepository.enabled.value
            onNodeWithTag("advanced_crash_reports").performClick()
            settle()
            // The dialog asks first: nothing changes on the click itself.
            assertEquals(before, SentrySettingsRepository.enabled.value)
            assertTrue(onAllNodes(isRoot()).fetchSemanticsNodes().size > 1)
            capture("advanced-crash-confirm")
        }
    }

    @Test fun aboutShowsVersionCreditsAndDeveloper() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        var supporters = false
        var licenses = false
        var checked = false
        show {
            DesktopAboutSettingsPage(
                eyebrow = "System", topInset = 64.dp, scrollToTopRequests = emptyFlow(),
                onSupportersContributorsClick = { supporters = true },
                onLicensesAttributionsClick = { licenses = true },
                onCheckForUpdatesClick = { checked = true },
                onTestUpdateBannerClick = {},
                showSupportersContributorsPage = true,
            )
        }
        assertEquals(1, count("about_version"))
        assertEquals(1, count("settings_section_developer"))
        capture("about")
        onNodeWithTag("about_check_updates").performClick()
        onNodeWithTag("about_supporters").performClick()
        onNodeWithTag("about_licenses").performClick()
        assertTrue(checked && supporters && licenses)
    }

    @Test fun licensesGroupEveryCreditAndKeepBack() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        var back = false
        show { DesktopLicensesAttributionsPage(topInset = 64.dp, scrollToTopRequests = emptyFlow(), onBack = { back = true }) }
        assertEquals(1, count("settings_section_nuvio"))
        assertEquals(1, count("settings_section_data"))
        // Every data source of today's page keeps its row.
        assertEquals(1, count("licenses_data_7"))
        capture("licenses")
        assertTrue(!back)
    }
}
