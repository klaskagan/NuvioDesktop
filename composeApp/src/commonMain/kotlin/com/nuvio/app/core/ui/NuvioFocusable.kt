package com.nuvio.app.core.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.app.controller.ControllerFocusEngine
import com.nuvio.app.controller.ControllerManager
import com.nuvio.app.isDesktop
import kotlin.concurrent.Volatile

fun Modifier.nuvioFocusBorder(
    shape: Shape,
    borderWidth: Dp = 3.dp,
): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val navigating by ControllerManager.isNavigationActive.collectAsState()
    // While the spatial engine drives the selection its own ring is the only one: Compose focus
    // left on a control (Home's "For you" tab) must not ring too (NUVIO-BUG-69).
    val engineSelection by ControllerFocusEngine.focusedNodeId.collectAsState()
    val tokens = MaterialTheme.nuvio
    this
        .onFocusChanged { focused = it.isFocused }
        .then(
            if (focused && navigating && isDesktop && engineSelection == null) Modifier.border(
                width = borderWidth,
                color = tokens.colors.focusRing,
                shape = shape,
            ) else Modifier,
        )
}

/**
 * Whether any focus target inside the tracked subtree currently holds focus.
 *
 * Compose offers no "is anything focused" query, but the desktop arrow dispatcher needs one to tell
 * a screen that has not been seeded yet (nothing focused) from a direction that simply has no
 * target (focused item at the edge of a row). Wrapping the app root with [nuvioTrackFocusPresence]
 * keeps the flag current.
 */
internal object FocusPresence {
    @Volatile
    var hasAnyFocus: Boolean = false
}

fun Modifier.nuvioTrackFocusPresence(): Modifier =
    onFocusChanged { FocusPresence.hasAnyFocus = it.hasFocus }

/** Whether focus is inside the floating top navigation bar: Down must enter the content. */
internal object TopBarFocus {
    @Volatile
    var hasFocus: Boolean = false
}

fun Modifier.nuvioTrackTopBarFocus(): Modifier =
    onFocusChanged { TopBarFocus.hasFocus = it.hasFocus }

/**
 * Entry point into the content area, used when focus leaves the navigation rail or the top bar.
 *
 * The content is a dynamic tree, so instead of guessing which item is first on the current screen,
 * the screen root becomes focusable: focusing it hands focus to its first focusable child on the
 * next frame. That keeps the handoff correct on every screen (hero, shelves, settings, details).
 *
 * Apply it to the root of the *selected* screen. Tab hosts keep previously visited tabs composed
 * but unplaced, and forwarding into an unplaced pane leaves focus stranded on the container.
 */
internal object ContentEntry {
    val requester = FocusRequester()

    @Volatile
    var attached: Boolean = false

    /** Returns true when the handoff was actually requested. */
    fun request(): Boolean {
        if (!attached) return false
        return runCatching { requester.requestFocus() }.isSuccess
    }
}

fun Modifier.nuvioContentEntry(): Modifier = composed {
    val focusManager = LocalFocusManager.current
    var entryFocused by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        ContentEntry.attached = true
        onDispose { ContentEntry.attached = false }
    }
    // Focusing the container is a request for "the first item of this screen", not a destination
    // the user should ever land on, so immediately delegate to the first focusable child.
    LaunchedEffect(entryFocused) {
        if (entryFocused) {
            focusManager.moveFocus(FocusDirection.Next)
        }
    }
    this
        .focusRequester(ContentEntry.requester)
        .onFocusChanged { entryFocused = it.isFocused }
        .focusable()
}
