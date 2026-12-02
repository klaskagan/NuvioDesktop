package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable

@Composable
internal expect fun FootballLineupsSettings(isTablet: Boolean)

/**
 * The PitchAPI key behind the player's football lineups (desktop only): Settings → Integrations
 * draws its own row from this.
 */
internal expect object FootballLineupsKey {
    val isSupported: Boolean
    fun read(): String
    fun save(key: String)
    /** True when PitchAPI accepts [key]. Throws only on cancellation. */
    suspend fun validate(key: String): Boolean
}
