package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlinx.coroutines.CoroutineScope

internal val LocalScreenActive = compositionLocalOf { true }

/** Whether the system has hidden the whole app (macOS ⌘H), which the window's lifecycle doesn't report. */
internal val LocalAppHidden = staticCompositionLocalOf { { false } }

/**
 * True while the window is on screen: not minimized, and its app not hidden. A window behind another
 * app still counts as shown, since part of it can be in view. For playback that nobody could see;
 * idle animation stops as soon as the window loses focus (`WindowInfo.isWindowFocused`).
 */
@Composable
internal fun isWindowShown(): Boolean {
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return lifecycleState.isAtLeast(Lifecycle.State.STARTED) && !LocalAppHidden.current()
}

@Composable
internal fun ScreenActivityEffect(
    vararg keys: Any?,
    block: suspend CoroutineScope.(Boolean) -> Unit,
) {
    val active = LocalScreenActive.current
    LaunchedEffect(active, *keys) { block(active) }
}
