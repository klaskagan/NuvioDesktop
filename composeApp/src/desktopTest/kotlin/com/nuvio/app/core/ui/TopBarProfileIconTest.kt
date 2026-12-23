package com.nuvio.app.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.nuvio.app.features.profiles.ActiveProfileMiniAvatar
import com.nuvio.app.features.settings.NavBarStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Without a loaded profile the bar's profile button draws a plain person icon. It had no colour of
 * its own, so it came out black on the dark bar (Dec 2026). It takes the bar's tint, hover included.
 */
@OptIn(ExperimentalTestApi::class)
class TopBarProfileIconTest {
    @Test
    fun profileIconWithoutAProfileTakesTheBarsTint() = runDesktopComposeUiTest(width = 1200, height = 200) {
        setContent {
            NuvioTheme {
                Box(Modifier.requiredSize(1200.dp, 200.dp).background(Color.Black)) {
                    DesktopMergedTopBar(
                        tabs = DesktopNavigationTabs(listOf("For you"), selectedIndex = null, onSelect = {}),
                        items = listOf(
                            FloatingNavigationItem(
                                label = "Settings",
                                selected = false,
                                onClick = {},
                                content = { ActiveProfileMiniAvatar(profile = null, avatars = emptyList(), selected = false, size = 28) },
                            ),
                        ),
                        windowWidth = 1200.dp,
                        navBarStyle = NavBarStyle.COMPACT,
                    )
                }
            }
        }
        fun iconColor(): Color {
            waitForIdle()
            val pixels = onNodeWithContentDescription("Profile", useUnmergedTree = true).captureToImage().toPixelMap()
            return (0 until pixels.width).flatMap { x -> (0 until pixels.height).map { y -> pixels[x, y] } }.maxBy { it.luminance() }
        }
        val idle = iconColor()
        assertEquals(RedesignColors.textMuted.luminance(), idle.luminance(), 0.03f, "icon colour $idle")

        onNodeWithContentDescription("Profile", useUnmergedTree = true).performMouseInput { moveTo(Offset(width / 2f, height / 2f)) }
        mainClock.advanceTimeBy(400)
        assertTrue(iconColor().luminance() > idle.luminance() + 0.05f, "the icon brightens on hover like its neighbours")
    }
}
