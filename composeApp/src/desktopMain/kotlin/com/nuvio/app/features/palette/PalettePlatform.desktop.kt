package com.nuvio.app.features.palette

import com.nuvio.app.core.storage.DesktopStorage
import com.nuvio.app.core.storage.ProfileScopedKey

internal actual object PaletteRecentsStorage {
    private val store = DesktopStorage.store("nuvio_command_palette")

    actual fun load(profileId: Int): String? = store.getString(ProfileScopedKey.of("recent_picks", profileId))

    actual fun save(profileId: Int, payload: String) {
        store.putString(ProfileScopedKey.of("recent_picks", profileId), payload)
    }

    /** Profile delete: removes every key this store keeps for [profileId]. */
    fun removeProfile(profileId: Int) {
        store.remove(ProfileScopedKey.of("recent_picks", profileId))
    }
}

/** The window's own full-screen keys (DesktopAppFullscreen): ⌃⌘F on macOS, F11 elsewhere. */
internal actual val paletteFullscreenShortcut: List<String> =
    if (System.getProperty("os.name").orEmpty().contains("mac", ignoreCase = true)) listOf("⌃", "⌘", "F") else listOf("F11")
