package com.nuvio.app.features.palette

/** The ⌘K palette is desktop only: nothing to keep here. */
internal actual object PaletteRecentsStorage {
    actual fun load(profileId: Int): String? = null

    actual fun save(profileId: Int, payload: String) = Unit
}

internal actual val paletteFullscreenShortcut: List<String> = emptyList()
