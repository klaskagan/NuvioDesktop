package com.nuvio.app.features.favorites

import com.nuvio.app.features.details.creditDate
import com.nuvio.app.features.details.personComingSoon
import com.nuvio.app.features.details.personStartWith
import com.nuvio.app.features.details.personTitleStarted
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tmdb.TmdbMetadataService
import com.nuvio.app.features.tracking.TrackingFavoriteEntry
import com.nuvio.app.features.tracking.TrackingFavorites
import com.nuvio.app.features.tracking.TrackingMediaKind
import com.nuvio.app.features.tracking.TrackingProviderRegistry
import com.nuvio.app.features.tracking.TrackingSettingsRepository
import com.nuvio.app.features.watched.WatchedRepository
import com.nuvio.app.features.watchprogress.CurrentDateProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.LocalDate

/**
 * The Favorites page's data: favorite titles from the titles source and favorite people from the
 * people source (Settings → Tracking → Favorites), bound to the profile they were loaded for. People
 * are filled in from TMDB (name, photo, credits) for the person cards and From your people.
 */
object FavoritesRepository {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState: StateFlow<FavoritesUiState> = _uiState.asStateFlow()

    private var titlesJob: Job? = null
    private var peopleJob: Job? = null
    private var watching: Job? = null
    private val personLimit = Semaphore(4)

    /** Starts loading, and reloads on a profile, source or favorites change. Safe to call often. */
    fun ensureLoaded() {
        if (watching?.isActive == true) return
        watching = scope.launch {
            combine(
                TrackingFavorites.registered,
                TrackingProviderRegistry.connectedProviderIds,
                TrackingSettingsRepository.uiState,
                ProfileRepository.state,
            ) { _, _, settings, profiles ->
                Triple(profiles.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId, settings.favoritesSource, settings.favoritePeopleSource) to
                    (TrackingFavorites.titlesProvider()?.providerId to TrackingFavorites.peopleProvider()?.providerId)
            }.distinctUntilChanged().collect { reload() }
        }
        scope.launch { TrackingFavorites.changes.drop(1).collect { reload(quiet = true) } }
    }

    /** Reads everything again (the page's Retry, or after a change). */
    fun reload(quiet: Boolean = false) {
        val profileId = ProfileRepository.activeProfileId
        val titles = TrackingFavorites.titlesProvider()
        val people = TrackingFavorites.peopleProvider()
        _uiState.update { state ->
            val sameProfile = state.profileId == profileId
            // Another source's list is never shown as this one's: a switched source starts blank and
            // shows the loading state, like a new profile (Trakt's titles stayed up under WeTrakr).
            val keepTitles = sameProfile && state.titlesSource == titles?.providerId
            val keepPeople = sameProfile && state.peopleSource == people?.providerId
            (if (sameProfile) state else FavoritesUiState(profileId = profileId)).copy(
                titlesSource = titles?.providerId,
                peopleSource = people?.providerId,
                canRank = titles?.supportsRank == true,
                canNote = titles?.supportsNotes == true,
                titlesLoading = titles != null && (!quiet || !keepTitles),
                peopleLoading = people != null && (!quiet || !keepPeople),
                titles = if (titles != null && keepTitles) state.titles else emptyList(),
                people = if (people != null && keepPeople) state.people else emptyList(),
                fromPeople = if (people != null && keepPeople) state.fromPeople else emptyList(),
                titlesError = keepTitles && state.titlesError,
                loaded = (keepTitles && keepPeople && state.loaded) || (titles == null && people == null),
            )
        }
        titlesJob?.cancel()
        titlesJob = titles?.let { provider ->
            scope.launch {
                val entries = runCatchingNonCancel { provider.listFavorites(profileId) }
                if (ProfileRepository.activeProfileId != profileId) return@launch
                if (entries != null) TrackingFavorites.remember(provider.providerId, entries)
                // A tracker without artwork (WeTrakr) gets posters, backdrops and logos from TMDB.
                val filled = entries?.let { list -> fillArtwork(list) }
                if (ProfileRepository.activeProfileId != profileId) return@launch
                _uiState.update {
                    it.copy(
                        titles = filled?.map { e -> FavoriteTitle(e, e.toPreview()) } ?: it.titles,
                        titlesError = entries == null,
                        titlesLoading = false,
                        loaded = it.loaded || !it.peopleLoading,
                    )
                }
            }
        }
        peopleJob?.cancel()
        peopleJob = people?.let { provider ->
            scope.launch {
                val list = runCatchingNonCancel { provider.listFavoritePeople(profileId) }
                if (ProfileRepository.activeProfileId != profileId) return@launch
                if (list == null) {
                    _uiState.update { it.copy(peopleError = true, peopleLoading = false, loaded = it.loaded || !it.titlesLoading) }
                    return@launch
                }
                val today = LocalDate.parse(CurrentDateProvider.todayIsoDate())
                val watchedItems = WatchedRepository.uiState.value.items
                val cards = coroutineScope {
                    list.sortedByDescending { it.listedAtEpochMs ?: 0L }.map { person ->
                        async {
                            val detail = person.tmdbId?.let { id ->
                                personLimit.withPermit { runCatchingNonCancel { TmdbMetadataService.fetchPersonDetail(id) } }
                            }
                            val known = detail?.let { d ->
                                (d.movieCredits + d.tvCredits).sortedByDescending { it.popularity ?: 0.0 }
                                    .map { it.name }.distinct().take(2).joinToString(" · ").takeIf { it.isNotBlank() }
                            }
                            val pick = detail?.let { d ->
                                personPick(
                                    person = d,
                                    today = today,
                                    comingSoon = personComingSoon(d, today),
                                    startWith = personStartWith(null, d.movieCredits + d.tvCredits, d.actingCredits, today) { personTitleStarted(it, watchedItems) },
                                )
                            }
                            val name = person.name ?: detail?.name ?: return@async null
                            val photo = person.profilePhoto ?: detail?.profilePhoto
                            FavoritePersonCard(
                                person = person,
                                name = name,
                                photo = photo,
                                knownFor = known ?: detail?.knownFor,
                                next = pick?.let { (preview, reason) ->
                                    FromPeopleCard(preview, name, photo, reason, preview.creditDate())
                                },
                                detail = detail,
                            )
                        }
                    }.awaitAll().filterNotNull()
                }
                if (ProfileRepository.activeProfileId != profileId) return@launch
                _uiState.update {
                    it.copy(
                        people = cards,
                        fromPeople = fromYourPeople(cards.mapNotNull { c -> c.next }),
                        peopleError = false,
                        peopleLoading = false,
                        loaded = it.loaded || !it.titlesLoading,
                    )
                }
            }
        }
    }

    /** Removes [title] from favorites (the page drops it at once, and restores it if refused). */
    suspend fun remove(title: FavoriteTitle): Boolean {
        _uiState.update { s -> s.copy(titles = s.titles.filterNot { it.entry == title.entry }) }
        val ok = TrackingFavorites.setFavorite(title.entry.reference, false)
        if (!ok) _uiState.update { s -> s.copy(titles = (s.titles + title).distinctBy { it.entry }) }
        return ok
    }

    /** Puts a removed favorite back (Undo). */
    suspend fun restore(title: FavoriteTitle): Boolean {
        _uiState.update { s -> s.copy(titles = (s.titles + title).distinctBy { it.entry }) }
        return TrackingFavorites.setFavorite(title.entry.reference, true)
    }

    suspend fun removePerson(card: FavoritePersonCard): Boolean {
        val id = card.person.tmdbId ?: return false
        _uiState.update { s -> s.copy(people = s.people.filterNot { it.person == card.person }) }
        val ok = TrackingFavorites.setPersonFavorite(id, false)
        if (!ok) _uiState.update { s -> s.copy(people = (s.people + card).distinctBy { it.person }) }
        return ok
    }

    /** Puts a removed person back (Undo). */
    suspend fun restorePerson(card: FavoritePersonCard): Boolean {
        val id = card.person.tmdbId ?: return false
        _uiState.update { s -> s.copy(people = (s.people + card).distinctBy { it.person }) }
        return TrackingFavorites.setPersonFavorite(id, true, card.person)
    }

    /** Saves a new note (blank clears it); the card shows it at once. */
    suspend fun setNote(title: FavoriteTitle, note: String?): Boolean {
        val provider = TrackingFavorites.titlesProvider() ?: return false
        val cleaned = note?.trim()?.takeIf { it.isNotEmpty() }
        val before = title.entry.note
        updateEntry(title) { it.copy(note = cleaned) }
        val ok = runCatchingNonCancel { provider.setNote(ProfileRepository.activeProfileId, title.entry, cleaned) } == true
        if (!ok) updateEntry(title) { it.copy(note = before) }
        return ok
    }

    /**
     * Applies a new order for the whole list ([ordered], every favorite, first is #1) at once and saves
     * it; restores the old ranks if the tracker refuses.
     */
    suspend fun saveOrder(ordered: List<FavoriteTitle>): Boolean {
        val provider = TrackingFavorites.titlesProvider() ?: return false
        val before = _uiState.value.titles
        val ranks = ordered.mapIndexed { index, t -> t.entry.listItemId to index + 1 }.toMap()
        _uiState.update { s ->
            s.copy(titles = s.titles.map { t ->
                val rank = ranks[t.entry.listItemId]
                if (rank != null) t.withEntry(t.entry.copy(rank = rank)) else t
            })
        }
        val ok = runCatchingNonCancel {
            provider.reorder(ProfileRepository.activeProfileId, ordered.mapNotNull { it.entry.listItemId })
        } == true
        if (!ok) _uiState.update { it.copy(titles = before) }
        return ok
    }

    private suspend fun fillArtwork(entries: List<TrackingFavoriteEntry>): List<TrackingFavoriteEntry> = coroutineScope {
        val settings = com.nuvio.app.features.tmdb.TmdbSettingsRepository.snapshot()
        entries.map { entry ->
            async {
                val tmdb = entry.ids.tmdb
                if (entry.poster != null || tmdb == null || !settings.enabled) return@async entry
                val meta = personLimit.withPermit {
                    runCatchingNonCancel {
                        TmdbMetadataService.fetchStandaloneMeta(if (entry.kind == TrackingMediaKind.MOVIE) "movie" else "series", "tmdb:$tmdb", settings)
                    }
                } ?: return@async entry
                entry.copy(
                    poster = meta.poster,
                    backdrop = entry.backdrop ?: meta.background,
                    logo = entry.logo ?: meta.logo,
                    overview = entry.overview ?: meta.description,
                    genres = entry.genres.ifEmpty { meta.genres },
                    rating = entry.rating ?: meta.imdbRating?.toDoubleOrNull(),
                )
            }
        }.awaitAll()
    }

    private fun updateEntry(title: FavoriteTitle, change: (TrackingFavoriteEntry) -> TrackingFavoriteEntry) {
        _uiState.update { s ->
            s.copy(titles = s.titles.map { if (it.entry.listItemId == title.entry.listItemId && it.entry.title == title.entry.title) it.withEntry(change(it.entry)) else it })
        }
    }

    private fun FavoriteTitle.withEntry(entry: TrackingFavoriteEntry) = copy(entry = entry, preview = entry.toPreview())

    private suspend fun <T> runCatchingNonCancel(block: suspend () -> T): T? = try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
}
