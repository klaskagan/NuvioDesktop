package com.nuvio.app.core.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType

/**
 * Pointer APIs that Compose only has on skiko targets (desktop, iOS): `PointerEvent.button` /
 * `PointerButton` and `Modifier.onPointerEvent`. Android's Compose lacks them, so commonMain goes
 * through these (NUVIO-BUG-58). The check is `:composeApp:compileAndroidMain`.
 */

/** True when this event was caused by the mouse "back" side button. Always false on Android. */
internal expect val PointerEvent.isMouseBackButton: Boolean

/** True when this event was caused by the mouse "forward" side button. Always false on Android. */
internal expect val PointerEvent.isMouseForwardButton: Boolean

/**
 * Calls [onEvent] for every pointer event of [eventType] (hover Enter/Exit/Move and so on). Desktop and
 * iOS use Compose's `onPointerEvent`; Android uses an equivalent `pointerInput` loop.
 */
internal expect fun Modifier.onPlatformPointerEvent(
    eventType: PointerEventType,
    onEvent: AwaitPointerEventScope.(event: PointerEvent) -> Unit,
): Modifier
