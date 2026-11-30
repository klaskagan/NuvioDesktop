package com.nuvio.app.navigation

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.ui.LocalScreenActive
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertTrue

/** A tab pane going inactive and active again (e.g. window minimised, lifecycle CREATED) without relayout. */
class HistoryExclusionReactivationReproTest {
    @get:Rule val compose = createComposeRule()

    @Test fun excludedRowStaysExcludedAfterScreenReactivates() {
        val exclusions = HistoryGestureExclusions()
        val active = mutableStateOf(true)
        val scroll = androidx.compose.foundation.ScrollState(0)
        compose.setContent {
            CompositionLocalProvider(LocalHistoryGestureExclusions provides exclusions, LocalScreenActive provides active.value) {
                Box(Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Row(
                        Modifier.size(200.dp, 50.dp).excludeFromHistoryGestures(scroll)
                            .horizontalScroll(scroll),
                    ) { Box(Modifier.size(1000.dp, 50.dp)) }
                }
            }
        }
        compose.waitForIdle()
        assertTrue(exclusions.contains(Offset(10f, 10f)), "row is excluded initially")
        compose.runOnIdle { active.value = false }
        compose.waitForIdle()
        compose.runOnIdle { active.value = true }
        compose.waitForIdle()
        assertTrue(exclusions.contains(Offset(10f, 10f)), "row must be excluded again once the screen is active")
    }
}

