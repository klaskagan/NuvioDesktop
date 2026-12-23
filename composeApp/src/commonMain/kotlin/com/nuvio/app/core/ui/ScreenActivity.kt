package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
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
internal fun isWindowShown(): Boolean = rememberWindowShown().value

/** [isWindowShown] as live state, for callbacks and coroutines that can't wait for a recomposition. */
@Composable
internal fun rememberWindowShown(): State<Boolean> {
    val lifecycleState = LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val appHidden = LocalAppHidden.current
    return remember(lifecycleState, appHidden) {
        derivedStateOf { lifecycleState.value.isAtLeast(Lifecycle.State.STARTED) && !appHidden() }
    }
}

/**
 * Runs [onAway] when the window goes away while [ready], and [onBack] when that ends. Never waits for a
 * recomposition: a hidden full-screen window on macOS may draw no frames, and a recomposition needs one,
 * so a pause passed down as a parameter would arrive only once the window is back (NUVIO-BUG-196).
 */
@Composable
internal fun WindowAwayEffect(
    key: Any?,
    ready: () -> Boolean = { true },
    onAway: () -> Unit,
    onBack: () -> Unit,
) {
    val shown = rememberWindowShown()
    val currentReady by rememberUpdatedState(ready)
    val currentOnAway by rememberUpdatedState(onAway)
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(key, shown) {
        var away = false
        snapshotFlow { !shown.value && currentReady() }.collect { nowAway ->
            if (nowAway == away) return@collect
            away = nowAway
            if (nowAway) currentOnAway() else currentOnBack()
        }
    }
}

@Composable
internal fun ScreenActivityEffect(
    vararg keys: Any?,
    block: suspend CoroutineScope.(Boolean) -> Unit,
) {
    val active = LocalScreenActive.current
    LaunchedEffect(active, *keys) { block(active) }
}
