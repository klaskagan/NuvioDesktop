package com.nuvio.app.core.storage

import com.nuvio.app.core.poster.CustomPosterUrlStorage
import com.nuvio.app.core.ui.CardDepthStyleStorage
import com.nuvio.app.core.ui.PosterCardStyleStorage
import com.nuvio.app.core.ui.TrailerVolumeStorage
import com.nuvio.app.features.addons.AddonStorage
import com.nuvio.app.features.autosync.AutoSyncPreferencesDesktop
import com.nuvio.app.features.collection.CollectionMobileSettingsStorage
import com.nuvio.app.features.collection.CollectionStorage
import com.nuvio.app.features.debrid.DebridSettingsStorage
import com.nuvio.app.features.details.MetaScreenSettingsStorage
import com.nuvio.app.features.details.SeasonViewModeStorage
import com.nuvio.app.features.gallery.KinopoiskKeyStorage
import com.nuvio.app.features.home.HomeCatalogSettingsStorage
import com.nuvio.app.features.library.LibraryDisplaySettingsStorage
import com.nuvio.app.features.library.LibraryStorage
import com.nuvio.app.features.mdblist.MdbListSettingsStorage
import com.nuvio.app.features.notifications.EpisodeReleaseNotificationsStorage
import com.nuvio.app.features.p2p.P2pSettingsStorage
import com.nuvio.app.features.palette.PaletteRecentsStorage
import com.nuvio.app.features.player.PlayerSettingsStorage
import com.nuvio.app.features.player.PlayerTrackPreferenceStorage
import com.nuvio.app.features.plugins.PluginStorage
import com.nuvio.app.features.reels.TrailerReelsStorage
import com.nuvio.app.features.search.DiscoverSelectionStorage
import com.nuvio.app.features.search.SearchHistoryStorage
import com.nuvio.app.features.search.SearchPreferencesStorage
import com.nuvio.app.features.settings.ThemeSettingsStorage
import com.nuvio.app.features.settings.desktop.DesktopOverviewLayoutStorage
import com.nuvio.app.features.shuffle.EpisodeShuffleStorage
import com.nuvio.app.features.streams.BingeGroupCacheStorage
import com.nuvio.app.features.streams.StreamBadgeSettingsStorage
import com.nuvio.app.features.streams.StreamLinkCacheStorage
import com.nuvio.app.features.tmdb.TmdbSettingsStorage
import com.nuvio.app.features.trakt.TraktCommentsStorage
import com.nuvio.app.features.trakt.TraktLibraryStorage
import com.nuvio.app.features.trakt.TraktSettingsStorage
import com.nuvio.app.features.watched.WatchedStorage
import com.nuvio.app.features.watchprogress.ContinueWatchingEnrichmentStorage
import com.nuvio.app.features.watchprogress.ContinueWatchingPreferencesStorage
import com.nuvio.app.features.watchprogress.WatchProgressStorage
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
        AddonStorage.removeProfile(profileId)
        AutoSyncPreferencesDesktop.removeProfile(profileId)
        BingeGroupCacheStorage.removeProfile(profileId)
        CardDepthStyleStorage.removeProfile(profileId)
        CollectionMobileSettingsStorage.removeProfile(profileId)
        CollectionStorage.removeProfile(profileId)
        ContinueWatchingEnrichmentStorage.removeProfile(profileId)
        ContinueWatchingPreferencesStorage.removeProfile(profileId)
        CustomPosterUrlStorage.removeProfile(profileId)
        DesktopOverviewLayoutStorage.removeProfile(profileId)
        DiscoverSelectionStorage.removeProfile(profileId)
        EpisodeReleaseNotificationsStorage.removeProfile(profileId)
        EpisodeShuffleStorage.removeProfile(profileId)
        HomeCatalogSettingsStorage.removeProfile(profileId)
        LibraryDisplaySettingsStorage.removeProfile(profileId)
        LibraryStorage.removeProfile(profileId)
        MetaScreenSettingsStorage.removeProfile(profileId)
        P2pSettingsStorage.removeProfile(profileId)
        PaletteRecentsStorage.removeProfile(profileId)
        PlayerTrackPreferenceStorage.removeProfile(profileId)
        PosterCardStyleStorage.removeProfile(profileId)
        SearchHistoryStorage.removeProfile(profileId)
        SearchPreferencesStorage.removeProfile(profileId)
        SeasonViewModeStorage.removeProfile(profileId)
        StreamBadgeSettingsStorage.removeProfile(profileId)
        ThemeSettingsStorage.removeProfile(profileId)
        TrailerReelsStorage.removeProfile(profileId)
        TrailerVolumeStorage.removeProfile(profileId)
        TraktCommentsStorage.removeProfile(profileId)
        TraktLibraryStorage.removeProfile(profileId)
        TraktSettingsStorage.removeProfile(profileId)
        WatchProgressStorage.removeProfile(profileId)
        WatchedStorage.removeProfile(profileId)
    }
}

/**
 * The keys a [DesktopStorage] store has saved, read from its file. Saves are queued on a background
 * writer, so the queued ones are written first ([DesktopStorage.flush]). For removers of keys whose
 * names cannot be listed in advance, such as hashed keys.
 */
internal fun desktopStoreSavedKeys(storeName: String): Set<String> {
    DesktopStorage.flush()
    val file = DesktopStorage.rootDir.resolve("$storeName.properties")
    if (!file.exists()) return emptySet()
    return runCatching {
        Properties().apply { Files.newInputStream(file).use(::load) }.stringPropertyNames()
    }.getOrDefault(emptySet())
}
