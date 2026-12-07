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
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.ui.RedesignTypography
import com.nuvio.app.features.home.components.HomeStateCard
import com.nuvio.app.features.home.components.HomeStateKind
import io.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test

/**
 * NUVIO-WORK-23 spike: can Roborazzi record and verify a desktop Compose screenshot here?
 *
 * Renders Home's "load failed" state card (shared [HomeStateCard]) and hands it to Roborazzi:
 * - plain run: captures nothing (Roborazzi's default task type is none).
 * - `-Proborazzi.test.record=true`: writes the golden PNG below.
 * - `-Proborazzi.test.verify=true`: compares against the golden and fails on a difference;
 *   the diff image goes to build/outputs/roborazzi.
 *
 * Self-contained so it can be dropped with its dependency line in composeApp/build.gradle.kts.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
class RoborazziSpikeTest {
    @Test
    fun homeLoadFailedCard() = runDesktopComposeUiTest(width = 600, height = 360) {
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
        onRoot().captureRoboImage(
            filePath = "src/desktopTest/screenshots/home-load-failed-card.png",
            roborazziOptions = RoborazziOptions(
                // Font anti-aliasing can differ by a few pixels between machines.
                compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.01f),
            ),
        )
    }
}
