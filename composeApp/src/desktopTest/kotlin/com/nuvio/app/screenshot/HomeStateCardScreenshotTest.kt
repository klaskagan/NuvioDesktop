package com.nuvio.app.screenshot

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.features.home.components.HomeStateCard
import com.nuvio.app.features.home.components.HomeStateKind
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test

/**
 * Screenshot of Home's "load failed" state card (shared [HomeStateCard]).
 *
 * Linux only (see [ScreenshotHost]): `verifyRoborazziDesktop` compares it with the reference below
 * and fails on any differing pixel, with a compare image in build/outputs/roborazzi;
 * `recordRoborazziDesktop` rewrites the reference. A plain desktopTest leaves this package out.
 */
@OptIn(ExperimentalTestApi::class)
class HomeStateCardScreenshotTest {
    @Test
    fun homeLoadFailedCard() {
        ScreenshotHost.assumeReferencesMatchThisHost()
        runDesktopComposeUiTest(width = 600, height = 360) {
            setContent {
                AppEnvironment {
                    RedesignTypography {
                        Column(Modifier.fillMaxSize().background(Color(0xFF0E0D0C)).padding(top = 40.dp)) {
                            HomeStateCard(HomeStateKind.LoadFailed, horizontalPadding = 32.dp, onRetry = {})
                        }
                    }
                }
            }
            waitForIdle()
            onRoot().captureRoboImage(filePath = "src/desktopTest/screenshots/home-load-failed-card.png")
        }
    }
}
