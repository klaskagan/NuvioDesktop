package com.nuvio.app

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

internal expect val isIos: Boolean
internal expect val isDesktop: Boolean
internal expect val isWindows: Boolean
internal expect val isMacOs: Boolean

/** The shortcut modifier as a key cap: ⌘ on a Mac, Ctrl elsewhere (NUVIO-BUG-86). */
internal val shortcutModifierKeyCap: String get() = if (isMacOs) "⌘" else "Ctrl"

internal expect val supportsPosterNavigationMotion: Boolean
