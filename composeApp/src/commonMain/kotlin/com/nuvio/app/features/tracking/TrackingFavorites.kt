package com.nuvio.app.features.tracking

import com.nuvio.app.core.i18n.userMessage
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.profiles.ProfileRepository
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.rating_failed
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/**
 * A tracker that keeps a favorites list (Trakt `/sync/favorites`, WeTrakr favorites). Shows and
 * films only; episodes are never favorites. What a tracker can do is declared by its capability
 * flags, so Settings → Tracking → Favorites lists every tracker that can keep a kind of favorite
 * without naming one (a new tracker, or Trakt adding people, shows up on its own).
 */
interface TrackingFavoritesProvider {
    val providerId: TrackingProviderId

    fun supports(media: TrackingMediaReference): Boolean = media.episode == null && media.ids.hasAny

    /** Whether [media] is a favorite, or null when that is not known (yet, or after a failure). */
    suspend fun isFavorite(profileId: Int, media: TrackingMediaReference): Boolean?

    /** Adds or removes [media]; false when the tracker refused. */
    suspend fun setFavorite(profileId: Int, media: TrackingMediaReference, favorite: Boolean): Boolean

    /** Whether this tracker keeps favorite films and shows. */
    val supportsTitles: Boolean get() = true

    /**
     * Where favorite films and shows are saved, when that is not the tracker's own favorites list
     * (MDBList keeps them in its library): Settings → Tracking → Favorites says so under the tracker.
     */
    val titlesStorage: StringResource? get() = null

    /** Whether this tracker keeps favorite people (WeTrakr does; Trakt's favorites are titles only). */
    val supportsPeople: Boolean get() = false

    /** Whether favorites carry a rank the user can reorder (Trakt). */
    val supportsRank: Boolean get() = false

    /** Whether favorites carry the user's note (Trakt, 500 characters). */
    val supportsNotes: Boolean get() = false

    /** Whether the person with this TMDB id is a favorite, or null when that is not known. */
    suspend fun isPersonFavorite(profileId: Int, tmdbPersonId: Int): Boolean? = null

    /**
     * Adds or removes a favorite person; false when the tracker refused or keeps no people. [person]
     * carries what the caller knows (name, photo, department) for trackers that store it as a
     * fallback (MDBList). A refusal with a reason for the user throws a [com.nuvio.app.core.i18n.UserFacing] error.
     */
    suspend fun setPersonFavorite(profileId: Int, tmdbPersonId: Int, favorite: Boolean, person: TrackingFavoritePerson? = null): Boolean = false

    /** Every favorite film and show, in the tracker's rank order; null after a failure. */
    suspend fun listFavorites(profileId: Int): List<TrackingFavoriteEntry>? = null

    /** Every favorite person; null after a failure. */
    suspend fun listFavoritePeople(profileId: Int): List<TrackingFavoritePerson>? = null

    /** Saves a new order for the whole favorites list: every list item id (films and shows), first is #1. */
    suspend fun reorder(profileId: Int, listItemIds: List<Long>): Boolean = false

    /** Sets or clears ([note] null or blank) the note on one favorite. */
    suspend fun setNote(profileId: Int, entry: TrackingFavoriteEntry, note: String?): Boolean = false
}

/** One favorite film or show as the tracker lists it. */
data class TrackingFavoriteEntry(
    val kind: TrackingMediaKind,
    val title: String,
    val year: Int? = null,
    val ids: TrackingExternalIds = TrackingExternalIds(),
    /** The tracker's own id for this list entry (reorder, notes). */
    val listItemId: Long? = null,
    val rank: Int? = null,
    val listedAtEpochMs: Long? = null,
    val note: String? = null,
    val poster: String? = null,
    val backdrop: String? = null,
    val logo: String? = null,
    val overview: String? = null,
    val genres: List<String> = emptyList(),
    val rating: Double? = null,
) {
    val reference: TrackingMediaReference
        get() = TrackingMediaReference(kind = kind, title = title, year = year, ids = ids, posterUrl = poster)
}

/** One favorite person; [tmdbId] opens the person page. */
data class TrackingFavoritePerson(
    val tmdbId: Int?,
    val name: String? = null,
    val profilePhoto: String? = null,
    val listedAtEpochMs: Long? = null,
    /** TMDB's known-for department ("Acting", "Directing"), when the caller knows it. */
    val department: String? = null,
)

data class TrackingFavoriteState(
    val provider: TrackingProviderId? = null,
    val isFavorite: Boolean = false,
) {
    val isAvailable: Boolean get() = provider != null
}

/** The stored value that turns a kind of favorite off (null means automatic). */
const val FAVORITES_SOURCE_OFF = "off"

/**
 * The one tracker a kind of favorite reads and saves to: the source picked in Settings → Tracking →
 * Favorites when it is connected and can keep that kind, otherwise the first capable connected
 * tracker in tracker order; none when the setting is Off.
 */
internal fun favoritesTarget(
    providers: Collection<TrackingFavoritesProvider>,
    connected: Set<TrackingProviderId>,
    setting: String?,
    capable: (TrackingFavoritesProvider) -> Boolean,
): TrackingFavoritesProvider? {
    if (setting == FAVORITES_SOURCE_OFF) return null
    val candidates = providers.filter { it.providerId in connected && capable(it) }.sortedBy { it.providerId.ordinal }
    val picked = TrackingProviderId.fromStorage(setting)?.let { id -> candidates.firstOrNull { it.providerId == id } }
    return picked ?: candidates.firstOrNull()
}

/**
 * Favorites everywhere: the Details ♥ in the Rate strip, Favorite on the person page and the
 * Favorites page. Titles and people each use their own source ([favoritesTarget]); a change shows
 * at once and rolls back if the tracker refuses it.
 */
object TrackingFavorites {
    private val providers = MutableStateFlow<Map<TrackingProviderId, TrackingFavoritesProvider>>(emptyMap())
    private val known = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val _changes = MutableStateFlow(0)
    private var failureMessage: String? = null

    /** Every registered favorites provider (Settings lists the capable ones). */
    val registered: StateFlow<Map<TrackingProviderId, TrackingFavoritesProvider>> = providers.asStateFlow()

    /** Bumps after every saved change, so the Favorites page reloads what changed elsewhere. */
    val changes: StateFlow<Int> = _changes.asStateFlow()

    fun register(provider: TrackingFavoritesProvider) {
        providers.update { it + (provider.providerId to provider) }
    }

    /** True while titles or people have a favorites source (the top bar's ♥ Favorites shows). */
    fun observeAvailable(): Flow<Boolean> =
        combine(providers, TrackingProviderRegistry.connectedProviderIds, TrackingSettingsRepository.uiState) { _, _, _ ->
            titlesProvider() != null || peopleProvider() != null
        }.distinctUntilChanged()

    fun titlesProvider(): TrackingFavoritesProvider? = favoritesTarget(
        providers.value.values,
        TrackingProviderRegistry.connectedProviderIds.value,
        TrackingSettingsRepository.uiState.value.favoritesSource,
    ) { it.supportsTitles }

    fun peopleProvider(): TrackingFavoritesProvider? = favoritesTarget(
        providers.value.values,
        TrackingProviderRegistry.connectedProviderIds.value,
        TrackingSettingsRepository.uiState.value.favoritePeopleSource,
    ) { it.supportsPeople }

    fun observe(media: TrackingMediaReference): Flow<TrackingFavoriteState> =
        combine(providers, TrackingProviderRegistry.connectedProviderIds, known, TrackingSettingsRepository.uiState) { _, _, _, _ ->
            current(media)
        }.distinctUntilChanged()

    fun current(media: TrackingMediaReference): TrackingFavoriteState {
        val provider = provider(media) ?: return TrackingFavoriteState()
        return TrackingFavoriteState(provider.providerId, known.value[key(provider.providerId, media)] == true)
    }

    /** Reads the favorite once per title and tracker, so the ♥ shows the tracker's answer. */
    suspend fun refresh(media: TrackingMediaReference) {
        val provider = provider(media) ?: return
        val answer = try {
            provider.isFavorite(ProfileRepository.activeProfileId, media)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        } ?: return
        known.update { it + (key(provider.providerId, media) to answer) }
    }

    suspend fun setFavorite(media: TrackingMediaReference, favorite: Boolean): Boolean = withContext(NonCancellable) {
        val provider = provider(media) ?: return@withContext false
        val key = key(provider.providerId, media)
        val before = known.value[key] == true
        known.update { it + (key to favorite) }
        failureMessage = null
        val saved = try {
            provider.setFavorite(ProfileRepository.activeProfileId, media, favorite)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            failureMessage = error.userMessage()
            false
        }
        if (!saved) known.update { it + (key to before) } else _changes.update { it + 1 }
        saved
    }

    /**
     * The person page's Favorite: offered while a tracker that keeps favorite people is the people
     * source; without one the button is not shown.
     */
    fun observePerson(tmdbPersonId: Int): Flow<TrackingFavoriteState> =
        combine(providers, TrackingProviderRegistry.connectedProviderIds, known, TrackingSettingsRepository.uiState) { _, _, _, _ ->
            currentPerson(tmdbPersonId)
        }.distinctUntilChanged()

    fun currentPerson(tmdbPersonId: Int): TrackingFavoriteState {
        val provider = peopleProvider() ?: return TrackingFavoriteState()
        return TrackingFavoriteState(provider.providerId, known.value[personKey(provider.providerId, tmdbPersonId)] == true)
    }

    suspend fun refreshPerson(tmdbPersonId: Int) {
        val provider = peopleProvider() ?: return
        val answer = try {
            provider.isPersonFavorite(ProfileRepository.activeProfileId, tmdbPersonId)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        } ?: return
        known.update { it + (personKey(provider.providerId, tmdbPersonId) to answer) }
    }

    suspend fun setPersonFavorite(
        tmdbPersonId: Int,
        favorite: Boolean,
        person: TrackingFavoritePerson? = null,
    ): Boolean = withContext(NonCancellable) {
        val provider = peopleProvider() ?: return@withContext false
        val key = personKey(provider.providerId, tmdbPersonId)
        val before = known.value[key] == true
        known.update { it + (key to favorite) }
        failureMessage = null
        val saved = try {
            provider.setPersonFavorite(ProfileRepository.activeProfileId, tmdbPersonId, favorite, person)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            failureMessage = error.userMessage()
            false
        }
        if (!saved) known.update { it + (key to before) } else _changes.update { it + 1 }
        saved
    }

    /**
     * Shows why the last favorite change was not saved, in the toast the Details ♥ has always used:
     * the tracker's own reason when it gave one (MDBList's favorite people limit), otherwise
     * "Couldn't update … on <tracker>".
     */
    suspend fun showSaveFailed(provider: TrackingProviderId?) {
        val message = failureMessage ?: getString(Res.string.rating_failed, provider?.displayName.orEmpty())
        failureMessage = null
        NuvioToastController.show(message)
    }

    /** Marks titles the Favorites page has listed, so a ♥ opened from there shows filled at once. */
    internal fun remember(provider: TrackingProviderId, entries: List<TrackingFavoriteEntry>) {
        known.update { map -> map + entries.associate { key(provider, it.reference) to true } }
    }

    /** Notes a saved change made outside [setFavorite] (reorder, note), so listeners reload. */
    internal fun notifyChanged() = _changes.update { it + 1 }

    private fun personKey(provider: TrackingProviderId, tmdbPersonId: Int) =
        "${ProfileRepository.activeProfileId}:${provider.storageId}:person:$tmdbPersonId"

    private fun provider(media: TrackingMediaReference): TrackingFavoritesProvider? =
        titlesProvider()?.takeIf { it.supports(media) }

    private fun key(provider: TrackingProviderId, media: TrackingMediaReference) =
        "${ProfileRepository.activeProfileId}:${provider.storageId}:${media.stableKey}"
}
