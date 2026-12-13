package com.nuvio.app.features.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.updater.*
import com.nuvio.app.navigation.DesktopHistoryNavigationHost
import com.nuvio.app.navigation.TabsRoute
import com.nuvio.app.navigation.clipToBoundsAllowingOpeningOverflow
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import kotlinx.coroutines.*
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*

/**
 * NUVIO-BUG-23: the playback opening covers the update banner and its actions.
 * Real updater + history host + opening; no remote checks, downloads or playback.
 */
@OptIn(ExperimentalTestApi::class)
class OpeningBannerCoverageTest {
    @Test fun openingCoversTheBannerAndRestoresItsClippingAfterBack() = verify(openingClick = false)
    @Test fun coveredBannerActionsDoNotReceivePointerClicks() = verify(openingClick = true)

    @Test fun overlappingOpeningsKeepCoverageUntilTheLastOwnerLeaves() = verify(openingClick = false, overlap = true)

    private fun verify(openingClick: Boolean, overlap: Boolean = false) = runDesktopComposeUiTest(width = 1000, height = 700) {
        check(System.getProperty("nuvio.test.isolatedHome") == "true")
        check(System.getProperty("java.util.prefs.PreferencesFactory") == "com.nuvio.app.core.storage.IsolatedPreferencesFactory")
        // UI tests turn the updater off (NUVIO-BUG-48). This one opts back in with an injected update.
        System.setProperty("nuvio.test.updaterBanner", "true")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        val update = AppUpdate("99.0.0", "Update fixture", "Fixture release notes", null,
            "unused.zip", "https://example.invalid/never-download", null)
        val controller = AppUpdaterController(scope, fetchUpdate = { Result.success(update) })
        var opening by mutableStateOf(false)
        var secondOpening by mutableStateOf(false)
        var backPresses = 0
        var bannerHeight = 0
        try {
            setContent {
                AppEnvironment {
                    AppUpdaterHost(controller, Modifier.fillMaxSize()) {
                        val height = LocalAppBannerHeightPx.current
                        SideEffect { bannerHeight = height }
                        DesktopHistoryNavigationHost(false, false, false, {}, {}) {
                            val stack = remember { NavBackStack<NavKey>(TabsRoute) }
                            NavDisplay(backStack = stack, onBack = {}, entryProvider = entryProvider {
                                entry<TabsRoute> {
                                    Box(Modifier.fillMaxSize().background(Color(0xFF126B4C))) {
                                        // An ordinary page must remain clipped underneath the banner.
                                        Box(Modifier.fillMaxWidth().height(50.dp).offset(y = (-50).dp).background(Color.Magenta))
                                        if (opening) OpeningOverlay(null, null, "Opening fixture", onBack = {
                                            backPresses++
                                            opening = false
                                        }, horizontalSafePadding = 0.dp)
                                        // The player's copy follows inside the player root, which clips like this.
                                        if (secondOpening) Box(Modifier.fillMaxSize().clipToBoundsAllowingOpeningOverflow()) {
                                            OpeningOverlay(null, null, "Incoming opening fixture", onBack = {
                                                backPresses++
                                                secondOpening = false
                                            }, horizontalSafePadding = 0.dp)
                                        }
                                    }
                                }
                            })
                        }
                    }
                }
            }
            controller.checkForUpdates(force = true, showNoUpdateFeedback = false)
            waitUntil(timeoutMillis = 5_000) { controller.uiState.value.showDialog && bannerHeight > 0 }
            mainClock.advanceTimeBy(500)
            waitForIdle()
            val initial = onRoot().captureToImage().toAwtImage()
            val probe = Offset(initial.width / 2f, bannerHeight / 2f)
            val bannerColor = initial.getRGB(probe.x.toInt(), probe.y.toInt()) and 0xffffff
            assertNotEquals(0, bannerColor)
            assertNotEquals(0xff00ff, bannerColor, "An ordinary page cannot draw over the banner")
            val notesBounds = onNodeWithContentDescription("Release notes").getUnclippedBoundsInRoot()
            val notesPoint = Offset((notesBounds.left.value + notesBounds.right.value) / 2, (notesBounds.top.value + notesBounds.bottom.value) / 2)
            mainClock.autoAdvance = false
            runOnIdle { opening = true; secondOpening = overlap }
            mainClock.advanceTimeByFrame()
            waitForIdle()
            if (!openingClick) {
                // The click case checks input alone, so each half of NUVIO-BUG-23 fails on its own.
                val firstFrame = onRoot().captureToImage().toAwtImage()
                assertEquals(0, firstFrame.getRGB(probe.x.toInt(), probe.y.toInt()) and 0xffffff,
                    "The opening must cover the banner on its first painted frame")
            }
            mainClock.autoAdvance = true
            if (overlap) {
                // As in the app: the stream screen's opening leaves, the player's copy stays.
                runOnIdle { opening = false }
                waitForIdle()
            }
            if (openingClick) {
                // Click the original banner action by coordinates, exercising real hit testing.
                onRoot().performMouseInput { click(notesPoint) }
                onNodeWithText("Release notes").assertDoesNotExist()
            } else {
                val covered = onRoot().captureToImage().toAwtImage()
                File("build/reports/opening-banner").mkdirs()
                ImageIO.write(covered, "png", File("build/reports/opening-banner/covered.png"))
                assertEquals(0, covered.getRGB(probe.x.toInt(), probe.y.toInt()) and 0xffffff,
                    "The full-window opening must paint over the update banner")
            }
            // Back is inside the old banner area and must still receive the pointer.
            val back = onNodeWithContentDescription("Close player").getUnclippedBoundsInRoot()
            val backPoint = Offset((back.left.value + back.right.value) / 2, (back.top.value + back.bottom.value) / 2)
            assertTrue(backPoint.y < bannerHeight)
            onRoot().performMouseInput { click(backPoint) }
            waitForIdle()
            assertEquals(1, backPresses)
            val restored = onRoot().captureToImage().toAwtImage()
            assertEquals(bannerColor, restored.getRGB(probe.x.toInt(), probe.y.toInt()) and 0xffffff,
                "Closing the opening restores the banner and normal page clipping")
            // The original action works again once the opening is gone.
            onNodeWithContentDescription("Release notes").performClick()
            onNodeWithText("Release notes").assertIsDisplayed()
        } finally {
            scope.cancel()
            System.clearProperty("nuvio.test.updaterBanner")
        }
    }
}
