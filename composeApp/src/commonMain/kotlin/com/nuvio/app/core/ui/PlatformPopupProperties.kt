package com.nuvio.app.core.ui

import androidx.compose.ui.window.PopupProperties

/**
 * A focusable popup laid out over the whole window, ignoring platform insets. On desktop the default
 * popup lays its content out under the title-bar inset (28 dp on macOS), so content drawn at root
 * coordinates sat 28 dp low. Android's `PopupProperties` has no `usePlatformInsets` (NUVIO-BUG-58).
 */
internal expect fun focusableFullWindowPopupProperties(): PopupProperties
