package com.nuvio.app.core.ui

import androidx.compose.ui.window.PopupProperties

internal actual fun focusableFullWindowPopupProperties(): PopupProperties =
    PopupProperties(focusable = true, usePlatformInsets = false)
