package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import java.awt.Desktop
import java.awt.desktop.AppHiddenEvent
import java.awt.desktop.AppHiddenListener

/**
 * Follows macOS hiding and showing the app (⌘H), for [LocalAppHidden]. Other systems have no such
 * state and always read false.
 */
@Composable
internal fun rememberAppHidden(): () -> Boolean {
    val hidden = remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val desktop = runCatching { Desktop.getDesktop() }.getOrNull()
            ?.takeIf { it.isSupported(Desktop.Action.APP_EVENT_HIDDEN) }
        val listener = object : AppHiddenListener {
            override fun appHidden(event: AppHiddenEvent) {
                hidden.value = true
            }

            override fun appUnhidden(event: AppHiddenEvent) {
                hidden.value = false
            }
        }
        desktop?.addAppEventListener(listener)
        onDispose { desktop?.removeAppEventListener(listener) }
    }
    return remember { { hidden.value } }
}
