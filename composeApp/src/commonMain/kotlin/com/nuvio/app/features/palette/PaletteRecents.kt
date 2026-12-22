package com.nuvio.app.features.palette

import com.nuvio.app.AppScreenTab
import com.nuvio.app.features.home.HomeTab
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.search.SearchPerson
import com.nuvio.app.features.settings.SettingsPage
import com.nuvio.app.features.settings.SettingsSearchTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One recent pick as saved: the row as it showed, and enough of its target to run it again.
 * Places, settings pages, titles and people are kept. Actions, Resume and search chips never are.
 */
@Serializable
internal data class PaletteRecentPick(
    val key: String,
    val kind: String,
    val label: String,
    val subtitle: String? = null,
    val id: String = "",
    val type: String = "",
    val extra: String = "",
    val poster: String? = null,
)

internal fun PaletteItem.toRecentPick(): PaletteRecentPick? {
    fun pick(kind: String, id: String = "", type: String = "", extra: String = "") =
        PaletteRecentPick(key, kind, label, subtitle, id, type, extra, poster)
    return when (val target = target) {
        is PaletteTarget.Tab -> pick("tab", target.tab.name)
        is PaletteTarget.HomeSection -> pick("home", target.tab.name)
        PaletteTarget.Downloads -> pick("downloads")
        PaletteTarget.TrailerReels -> pick("reels")
        is PaletteTarget.Folder -> pick("folder", target.collectionId, target.folderId, target.title)
        is PaletteTarget.SettingsRailPage -> pick("rail", target.page.name)
        is PaletteTarget.Setting -> when (val setting = target.target) {
            // The row and its section ride in type and extra, empty in picks saved before them.
            is SettingsSearchTarget.Page -> pick("setting", setting.page.name, target.row, target.section)
            SettingsSearchTarget.Collections -> pick("collections")
            // Switch profile and Check for updates are actions, not places to go back to.
            else -> null
        }
        is PaletteTarget.Title -> pick("title", target.meta.id, target.meta.type, target.meta.releaseInfo.orEmpty())
        // The department decides whether the person page leads with crew credits.
        is PaletteTarget.Person -> pick("person", target.person.tmdbId.toString(), extra = target.person.department.orEmpty())
        is PaletteTarget.Resume, is PaletteTarget.Action, is PaletteTarget.Surprise, is PaletteTarget.Query -> null
    }
}

/** The saved target, or null when it no longer exists in this build (a renamed page). */
internal fun PaletteRecentPick.target(): PaletteTarget? = runCatching {
    when (kind) {
        "tab" -> PaletteTarget.Tab(AppScreenTab.valueOf(id))
        "home" -> PaletteTarget.HomeSection(HomeTab.valueOf(id))
        "downloads" -> PaletteTarget.Downloads
        "reels" -> PaletteTarget.TrailerReels
        "folder" -> PaletteTarget.Folder(id, type, extra)
        "rail" -> PaletteTarget.SettingsRailPage(SettingsPage.valueOf(id))
        "setting" -> PaletteTarget.Setting(SettingsSearchTarget.Page(SettingsPage.valueOf(id)), row = type, section = extra)
        "collections" -> PaletteTarget.Setting(SettingsSearchTarget.Collections)
        "title" -> PaletteTarget.Title(
            MetaPreview(id = id, type = type, name = label, poster = poster, releaseInfo = extra.takeIf { it.isNotEmpty() }),
        )
        "person" -> PaletteTarget.Person(
            SearchPerson(tmdbId = id.toInt(), name = label, profilePhoto = poster, department = extra.takeIf { it.isNotEmpty() }),
        )
        else -> null
    }
}.getOrNull()

/** Newest first, one entry per row, at most [PaletteRecentLimit]. */
internal fun List<PaletteRecentPick>.withPick(pick: PaletteRecentPick): List<PaletteRecentPick> =
    (listOf(pick) + filterNot { it.key == pick.key }).take(PaletteRecentLimit)

/**
 * Recent picks, per profile (design "Palette · open": the last 5, newest first). The list is bound
 * to the profile it was loaded for and saved under that profile, so a profile switch never moves
 * one profile's picks to another.
 */
internal object PaletteRecentsRepository {
    private val json = Json { ignoreUnknownKeys = true }
    private val _picks = MutableStateFlow<List<PaletteRecentPick>>(emptyList())
    private var loadedFor: Int? = null

    /** The active profile's picks, reloaded when the profile changed since the last read. */
    fun picks(): StateFlow<List<PaletteRecentPick>> {
        ensureLoaded(ProfileRepository.activeProfileId)
        return _picks.asStateFlow()
    }

    fun record(item: PaletteItem) {
        val pick = item.toRecentPick() ?: return
        val profile = ProfileRepository.activeProfileId
        ensureLoaded(profile)
        val updated = _picks.value.withPick(pick)
        if (updated == _picks.value) return
        _picks.value = updated
        PaletteRecentsStorage.save(profile, json.encodeToString(updated))
    }

    /** Profile delete: a new profile at this index reads its own saved picks, not the ones in memory. */
    fun forgetProfile(profileId: Int) {
        if (loadedFor != profileId) return
        loadedFor = null
        _picks.value = emptyList()
    }

    private fun ensureLoaded(profile: Int) {
        if (loadedFor == profile) return
        loadedFor = profile
        _picks.value = PaletteRecentsStorage.load(profile)
            ?.let { runCatching { json.decodeFromString<List<PaletteRecentPick>>(it) }.getOrNull() }
            .orEmpty()
            .take(PaletteRecentLimit)
    }
}

internal expect object PaletteRecentsStorage {
    fun load(profileId: Int): String?
    fun save(profileId: Int, payload: String)
}

/** Keys that toggle full screen on this platform, shown on the action's row. */
internal expect val paletteFullscreenShortcut: List<String>
