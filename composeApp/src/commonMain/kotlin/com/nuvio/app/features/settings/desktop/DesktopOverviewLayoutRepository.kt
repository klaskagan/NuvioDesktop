package com.nuvio.app.features.settings.desktop

import com.nuvio.app.features.profiles.ProfileRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * The active profile's Overview layout. State is bound to the profile it was loaded for and saved
 * to that profile explicitly, so a profile switch mid-edit can't write one profile's board into the
 * other's (project skill, "Profile-scoped repositories"; `HomeCatalogSettingsRepository` is the
 * reference).
 */
internal object DesktopOverviewLayoutRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val idsSerializer = ListSerializer(String.serializer())

    private val _layout = MutableStateFlow(DesktopOverviewLayout.Default)
    val layout: StateFlow<DesktopOverviewLayout> = _layout.asStateFlow()

    private var loadedProfileId: Int? = null

    fun ensureLoaded() {
        val profileId = ProfileRepository.activeProfileId
        if (loadedProfileId != profileId) load(profileId)
    }

    fun onProfileChanged() = load(ProfileRepository.activeProfileId)

    fun clearLocalState() {
        loadedProfileId = null
        _layout.value = DesktopOverviewLayout.Default
    }

    fun update(transform: (DesktopOverviewLayout) -> DesktopOverviewLayout) {
        ensureLoaded()
        val profileId = loadedProfileId ?: return
        val next = transform(_layout.value)
        if (next == _layout.value) return
        _layout.value = next
        DesktopOverviewLayoutStorage.savePayload(encode(next.ids), profileId)
    }

    fun resetToDefault() = update { DesktopOverviewLayout.Default }

    /** The stored ids for profile sync, or null when this profile never arranged Overview. */
    fun exportForSync(): List<String>? = decode(DesktopOverviewLayoutStorage.loadPayload())

    /**
     * A pulled layout. Null means the other device didn't send one (an older build): keep ours, so
     * that device can't reset this board.
     */
    fun applyFromSync(ids: List<String>?) {
        if (ids == null) return
        DesktopOverviewLayoutStorage.savePayload(encode(ids))
        onProfileChanged()
    }

    private fun load(profileId: Int) {
        loadedProfileId = profileId
        _layout.value = DesktopOverviewLayout.of(decode(DesktopOverviewLayoutStorage.loadPayload(profileId)))
    }

    private fun encode(ids: List<String>): String = json.encodeToString(idsSerializer, ids)

    private fun decode(payload: String?): List<String>? =
        payload?.takeIf { it.isNotBlank() }?.let { runCatching { json.decodeFromString(idsSerializer, it) }.getOrNull() }
}
