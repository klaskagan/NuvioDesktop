package com.nuvio.app.core.storage

import com.nuvio.app.features.debrid.DebridSettingsStorage
import com.nuvio.app.features.gallery.KinopoiskKeyStorage
import com.nuvio.app.features.mdblist.MdbListSettingsStorage
import com.nuvio.app.features.player.PlayerSettingsStorage
import com.nuvio.app.features.plugins.PluginStorage
import com.nuvio.app.features.streams.StreamLinkCacheStorage
import com.nuvio.app.features.tmdb.TmdbSettingsStorage
import java.nio.file.Files
import java.util.Properties
import kotlin.io.path.exists

internal actual object PlatformProfileDataCleaner {
    actual fun removeProfile(profileId: Int) {
        DebridSettingsStorage.removeProfile(profileId)
        TmdbSettingsStorage.removeProfile(profileId)
        MdbListSettingsStorage.removeProfile(profileId)
        KinopoiskKeyStorage.removeProfile(profileId)
        PlayerSettingsStorage.removeProfile(profileId)
        PluginStorage.removeProfile(profileId)
        StreamLinkCacheStorage.removeProfile(profileId)
    }
}

/**
 * The keys a [DesktopStorage] store has saved, read from its file (each change of a store is saved
 * at once). For removers of keys whose names cannot be listed in advance, such as hashed keys.
 */
internal fun desktopStoreSavedKeys(storeName: String): Set<String> {
    val file = DesktopStorage.rootDir.resolve("$storeName.properties")
    if (!file.exists()) return emptySet()
    return runCatching {
        Properties().apply { Files.newInputStream(file).use(::load) }.stringPropertyNames()
    }.getOrDefault(emptySet())
}
