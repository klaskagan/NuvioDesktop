package com.nuvio.app

import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.nuvio.app.core.ui.BackdropClearDebounceMs
import com.nuvio.app.core.ui.BackdropFocusController
import com.nuvio.app.core.ui.LastShownBackdrop
import com.nuvio.app.core.ui.ShellBackdrop
import com.nuvio.app.core.ui.ShellBackdropMode
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.settings.DesktopNavigationLayout
import com.nuvio.app.features.settings.SettingsBackground
import com.nuvio.app.features.settings.ThemeSettingsRepository
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The tabs shell owns one ambient backdrop. Real app integration: run with
 * -I scripts/desktop-ui-tests.init.gradle to isolate profile storage.
 */
@OptIn(ExperimentalTestApi::class)
class ShellBackdropUiTest {
    @Test fun backdropRunsUnderTheSidebarOnBackdropTabsOnly() = runDesktopComposeUiTest(width = 1200, height = 900) {
        assumeTrue("Full app tests require isolated profile storage; use scripts/desktop-ui-tests.init.gradle",
            System.getProperty("nuvio.test.isolatedHome") == "true")
        ThemeSettingsRepository.ensureLoaded()
        ThemeSettingsRepository.setDesktopNavigationLayout(DesktopNavigationLayout.Sidebar)
        ThemeSettingsRepository.setShellBackdrop(ShellBackdropMode.Ambient)
        HomeCatalogSettingsRepository.setSeasonalCollectionsEnabled(false)
        setContent {
            AppEnvironment {
                MainAppContent(initialTab = AppScreenTab.Search, ownsAppRuntime = false, showLaunchOverlay = false)
            }
        }
        val searchAmbient = capture("search-ambient")

        onNodeWithContentDescription("Search").performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(600)
        capture("search-ambient-sidebar-hovered")
        onRoot().performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(600)

        onNodeWithContentDescription("Library").performClick()
        mainClock.advanceTimeBy(600)
        val library = capture("library")

        onNodeWithContentDescription("Settings").performClick()
        mainClock.advanceTimeBy(600)
        val settings = capture("settings")
        // Settings → Navigation & background → "App" puts Settings back on the shell backdrop.
        runOnIdle { ThemeSettingsRepository.setSettingsBackground(SettingsBackground.App) }
        mainClock.advanceTimeBy(600)
        val settingsOnApp = capture("settings-app-background")
        runOnIdle { ThemeSettingsRepository.setSettingsBackground(SettingsBackground.Default) }

        onNodeWithContentDescription("Search").performClick()
        mainClock.advanceTimeBy(600)
        runOnIdle { ThemeSettingsRepository.setShellBackdrop(ShellBackdropMode.Solid) }
        mainClock.advanceTimeBy(600)
        val searchSolid = capture("search-solid")
        runOnIdle { ThemeSettingsRepository.setShellBackdrop(ShellBackdropMode.Ambient) }

        // A point in the collapsed sidebar strip, below the navigation items.
        val x = 34
        val y = 860
        val solid = searchSolid.getRGB(x, y)
        assertNotEquals(solid, searchAmbient.getRGB(x, y), "Search's backdrop should show through the frosted sidebar")
        assertNotEquals(solid, library.getRGB(x, y), "Library is a backdrop tab: its backdrop shows through the sidebar")
        // Desktop Settings is black by default (SettingsBackground.Default), the solid shell colour.
        assertEquals(solid, settings.getRGB(x, y), "Settings sits on black by default")
        assertNotEquals(solid, settingsOnApp.getRGB(x, y), "With the App background, Settings' backdrop shows through the sidebar")
    }

    @Test fun cinematicBackdropKeepsRenderedArtworkAcrossSlowMetadataAndUncachedEntry() =
        runDesktopComposeUiTest(width = 480, height = 360) {
            assumeTrue("App preferences require the isolated test profile",
                System.getProperty("nuvio.test.isolatedHome") == "true")
            val previous = LastShownBackdrop.artwork
            val painted = BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB).apply {
                for (y in 0 until height) for (x in 0 until width) setRGB(x, y, 0xFFFF2010.toInt())
            }.toComposeImageBitmap()
            val source = LastShownBackdrop.Artwork("file:///nuvio-test-source.png", painted)
            val loading = mutableStateOf(true)
            val hasDestinationUrl = mutableStateOf(false)
            val detailsWithoutMetadata = BackdropFocusController()
            val detailsWithUrl = BackdropFocusController("file:///nuvio-test-uncached-destination.png")
            try {
                LastShownBackdrop.artwork = source
                mainClock.autoAdvance = false
                setContent {
                    AppEnvironment {
                        key(hasDestinationUrl.value) {
                            ShellBackdrop(
                                controller = if (hasDestinationUrl.value) detailsWithUrl else detailsWithoutMetadata,
                                awaitingArtwork = loading.value,
                            )
                        }
                    }
                }
                mainClock.advanceTimeByFrame()
                val holdingSource = capture("cinematic-awaiting-metadata").getRGB(240, 280)
                mainClock.advanceTimeBy(BackdropClearDebounceMs + 1000)
                assertEquals(holdingSource, capture("cinematic-slow-metadata").getRGB(240, 280))

                runOnIdle { loading.value = false }
                // The clear debounce (Flow.debounce) waits in real time, not on mainClock: stepping the
                // clock alone passed on a slow machine and failed on a fast one (NUVIO-BUG-49). Step the
                // clock for the effect and the 520 ms crossfade, and let real time pass for the debounce.
                val clearDeadline = System.currentTimeMillis() + BackdropClearDebounceMs + 8_000
                var mesh = holdingSource
                while (mesh == holdingSource && System.currentTimeMillis() < clearDeadline) {
                    Thread.sleep(100)
                    mainClock.advanceTimeBy(250)
                    waitForIdle()
                    mesh = onRoot().captureToImage().toAwtImage().getRGB(240, 280)
                }
                // Let the crossfade finish before the capture that is kept for review.
                repeat(4) { mainClock.advanceTimeBy(250); waitForIdle() }
                mesh = capture("cinematic-missing-artwork").getRGB(240, 280)
                assertNotEquals(mesh, holdingSource)

                runOnIdle { hasDestinationUrl.value = true }
                mainClock.advanceTimeByFrame()
                assertEquals(holdingSource, capture("cinematic-uncached-entry").getRGB(240, 280))
            } finally {
                LastShownBackdrop.artwork = previous
            }
        }

    private fun SkikoComposeUiTest.capture(name: String): BufferedImage {
        waitForIdle()
        val image = onRoot().captureToImage().toAwtImage()
        val directory = File("build/reports/shell-backdrop").apply { mkdirs() }
        ImageIO.write(image, "png", File(directory, "$name.png"))
        return image
    }
}
