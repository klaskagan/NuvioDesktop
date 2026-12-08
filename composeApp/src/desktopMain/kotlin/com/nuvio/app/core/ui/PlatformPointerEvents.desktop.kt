package com.nuvio.app.core.ui

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent

@OptIn(ExperimentalComposeUiApi::class)
internal actual val PointerEvent.isMouseBackButton: Boolean
    get() = button == PointerButton.Back

@OptIn(ExperimentalComposeUiApi::class)
internal actual val PointerEvent.isMouseForwardButton: Boolean
    get() = button == PointerButton.Forward

@OptIn(ExperimentalComposeUiApi::class)
internal actual fun Modifier.onPlatformPointerEvent(
    eventType: PointerEventType,
    onEvent: AwaitPointerEventScope.(event: PointerEvent) -> Unit,
): Modifier = onPointerEvent(eventType, onEvent = onEvent)
