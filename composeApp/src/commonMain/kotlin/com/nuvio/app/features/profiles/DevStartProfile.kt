package com.nuvio.app.features.profiles

import co.touchlab.kermit.Logger

/**
 * Development: opens a run on one profile (-Pnuvio.desktop.profile=Test) without saving that choice.
 *
 * Review apps share the real app's profile storage, so playback in them scrobbles to every tracker
 * connected on the active profile. Starting them on a test profile keeps the everyday profile's
 * Trakt, WeTrakr and Nuvio Continue Watching untouched. While it is set, [ProfileRepository] keeps
 * the stored last profile as it was, so the regular app still opens on the everyday profile.
 */
object DevStartProfile {
    private val log = Logger.withTag("DevStartProfile")

    var requested: String? = null
        private set

    val isActive: Boolean get() = requested != null

    fun request(spec: String?) {
        requested = spec?.trim()?.takeIf(String::isNotEmpty)
    }

    /** The requested profile among [profiles], or null to fall back to the normal startup choice. */
    fun pick(profiles: List<NuvioProfile>): NuvioProfile? {
        val spec = requested ?: return null
        if (profiles.isEmpty()) return null
        val profile = matchDevStartProfile(spec, profiles)
        when {
            profile == null -> log.w {
                "No profile \"$spec\". Profiles: ${profiles.joinToString { "${it.profileIndex} ${it.name}" }}"
            }
            profile.pinEnabled -> log.w { "Profile \"${profile.name}\" has a PIN, choose it in the profile picker" }
        }
        return profile?.takeUnless { it.pinEnabled }
    }
}

/** Matches a profile by name (case and surrounding spaces ignored) or by its number. */
internal fun matchDevStartProfile(spec: String, profiles: List<NuvioProfile>): NuvioProfile? {
    val wanted = spec.trim()
    return profiles.firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }
        ?: wanted.toIntOrNull()?.let { index -> profiles.firstOrNull { it.profileIndex == index } }
}
