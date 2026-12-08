package com.nuvio.app.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

// Android routes the mouse back button to the system back gesture, so these never match here.
internal actual val PointerEvent.isMouseBackButton: Boolean
    get() = false

internal actual val PointerEvent.isMouseForwardButton: Boolean
    get() = false

internal actual fun Modifier.onPlatformPointerEvent(
    eventType: PointerEventType,
    onEvent: AwaitPointerEventScope.(event: PointerEvent) -> Unit,
): Modifier = composed {
    val currentOnEvent by rememberUpdatedState(onEvent)
    pointerInput(eventType) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                if (event.type == eventType) currentOnEvent(event)
            }
        }
    }
}
