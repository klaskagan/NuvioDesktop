package com.nuvio.app.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/**
 * NUVIO-BUG-58 moved the desktop-only pointer and popup APIs that commonMain used behind
 * expect/actual helpers so Android compiles. Desktop must keep the exact behaviour: the mouse
 * side buttons (Back/Forward in MainAppContent and the player), hover Enter/Move/Exit (Details
 * "Your stats"), and the Home card menu's focusable popup that ignores the title-bar inset.
 */
@OptIn(ExperimentalTestApi::class)
class PlatformPointerEventsDesktopTest {
    @Test
    fun sideButtonsAreRecognisedOnlyForTheirOwnButton() = runDesktopComposeUiTest(width = 400, height = 400) {
        val presses = mutableListOf<String>()
        setContent {
            Box(
                Modifier.size(200.dp).testTag("target").pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            if (event.type == PointerEventType.Press) {
                                presses += when {
                                    event.isMouseBackButton -> "back"
                                    event.isMouseForwardButton -> "forward"
                                    else -> "other"
                                }
                            }
                        }
                    }
                },
            )
        }
        val target = onNodeWithTag("target")
        target.performMouseInput { press(MouseButton(DesktopBackButtonId)); release(MouseButton(DesktopBackButtonId)) }
        target.performMouseInput { press(MouseButton(DesktopForwardButtonId)); release(MouseButton(DesktopForwardButtonId)) }
        target.performMouseInput { click(center, button = MouseButton.Primary) }
        target.performMouseInput { click(center, button = MouseButton.Secondary) }
        runOnIdle { assertEquals(listOf("back", "forward", "other", "other"), presses) }
    }

    @Test
    fun platformPointerEventReportsHoverEnterMoveAndExit() = runDesktopComposeUiTest(width = 400, height = 400) {
        val events = mutableListOf<String>()
        setContent {
            Box(Modifier.size(400.dp)) {
                Box(
                    Modifier.size(100.dp).testTag("hover")
                        .onPlatformPointerEvent(PointerEventType.Enter) { events += "enter" }
                        .onPlatformPointerEvent(PointerEventType.Move) { event ->
                            // The handler runs in AwaitPointerEventScope, so it can read the node size.
                            if (event.changes.first().position.x <= size.width) events += "move"
                        }
                        .onPlatformPointerEvent(PointerEventType.Exit) { events += "exit" },
                )
            }
        }
        val hover = onNodeWithTag("hover")
        hover.performMouseInput { moveTo(center) }
        hover.performMouseInput { moveBy(androidx.compose.ui.geometry.Offset(5f, 5f)) }
        hover.performMouseInput { moveTo(androidx.compose.ui.geometry.Offset(width * 3f, height * 3f)) }
        runOnIdle {
            assertEquals("enter", events.first())
            assertTrue("move" in events)
            assertEquals("exit", events.last())
        }
    }

    @Test
    fun cardMenuPopupIsFocusableAndIgnoresPlatformInsets() {
        val properties = focusableFullWindowPopupProperties()
        assertTrue(properties.focusable)
        assertFalse(properties.usePlatformInsets)
    }

    private companion object {
        // Desktop Compose numbers the side buttons PointerButton.Back = 3 and PointerButton.Forward = 4.
        const val DesktopBackButtonId = 3
        const val DesktopForwardButtonId = 4
    }
}
