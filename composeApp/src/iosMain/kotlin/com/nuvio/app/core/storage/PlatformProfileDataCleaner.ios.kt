package com.nuvio.app.core.storage

internal actual object PlatformProfileDataCleaner {
    // Desktop only for now: on this platform a profile delete removes the tracker sign-ins and the
    // downloads list (common code), not the other stores' profile-scoped keys.
    actual fun removeProfile(profileId: Int) = Unit
}
