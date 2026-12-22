package com.nuvio.app.core.storage

import com.nuvio.app.core.sync.ProfileSettingsSyncBaseStorage
import com.nuvio.app.core.tracking.ensureTrackingProvidersRegistered
import com.nuvio.app.features.downloads.DownloadsRepository
import com.nuvio.app.features.palette.PaletteRecentsRepository
import com.nuvio.app.features.profiles.ProfilePinCacheStorage
import com.nuvio.app.features.reels.TrailerReelsRepository
import com.nuvio.app.features.servers.ServerRepository
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.watchprogress.ContinueWatchingEnrichmentCache

/**
 * Removes what one profile stored on this device: its tracker sign-ins and their sync state, its
 * downloads list, and the profile-scoped keys of the platform stores (library, watched history,
 * progress, addons, settings, provider keys, caches). Profile delete runs it for the deleted index
 * and profile create for the index it is about to use, so a new profile that reuses an index starts
 * clean. Files already downloaded stay on disk. Revoking tokens at the providers is not done here.
 *
 * A new store that keeps data per profile is added here (or to [PlatformProfileDataCleaner]), to
 * ProfileRepository.selectProfile and to LocalAccountDataCleaner.wipe;
 * ProfileScopedStoresGuardTest fails when one of the three is missing.
 */
internal object ProfileLocalDataCleaner {
    fun removeProfile(profileId: Int) {
        // A background save still waiting for this profile must not land after the removal.
        PendingProfileWrites.flushAll()
        ensureTrackingProvidersRegistered()
        TrackingProviderRegistry.removeStoredProfiles(listOf(profileId))
        DownloadsRepository.removeProfile(profileId)
        ProfileSettingsSyncBaseStorage.removeProfile(profileId)
        ProfilePinCacheStorage.removePayload(profileId)
        ContinueWatchingEnrichmentCache.clearAll(profileId)
        TrailerReelsRepository.forgetProfile(profileId)
        PaletteRecentsRepository.forgetProfile(profileId)
        ServerRepository.removeProfile(profileId)
        PlatformProfileDataCleaner.removeProfile(profileId)
    }
}

/** The platform stores' part of [ProfileLocalDataCleaner]. */
internal expect object PlatformProfileDataCleaner {
    fun removeProfile(profileId: Int)
}
