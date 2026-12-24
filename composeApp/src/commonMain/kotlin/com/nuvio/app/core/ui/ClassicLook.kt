package com.nuvio.app.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * True on the screens that keep their look from before the desktop redesign: sign-in, Who's watching
 * and the PIN pad. Dialogs, toasts and focus rings inside them stay as they were.
 */
internal val LocalClassicLook = staticCompositionLocalOf { false }

@Composable
internal fun ClassicLook(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalClassicLook provides true, content = content)
}
