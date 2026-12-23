package com.nuvio.app.features.search

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull

private const val PLAYABILITY_LOOKUP_CONCURRENCY = 8
private const val PLAYABILITY_REQUEST_TIMEOUT_MS = 2_000L
private const val PLAYABILITY_LOOKUP_DEADLINE_MS = 3_000L

/** What TMDB said about a result's IMDb id. */
internal sealed interface ImdbLookup {
    data class Found(val imdbId: String) : ImdbLookup

    /** TMDB answered: the title has no IMDb id. */
    data object None : ImdbLookup

    /** No answer in time, so nothing is known about the title. */
    data object TimedOut : ImdbLookup
}

/**
 * The TMDB to IMDb lookups behind "Hide unplayable results". One search or service page needs up to
 * a few hundred, which used to start all at once (NUVIO-BUG-169). Every page shares one limit here.
 *
 * A request gets [requestTimeoutMs] once it starts. The wait for a turn counts towards
 * [deadlineMs], so a TMDB that doesn't answer can't hold a page up for one timeout per batch.
 */
internal class PlayabilityLookups(
    concurrency: Int = PLAYABILITY_LOOKUP_CONCURRENCY,
    private val requestTimeoutMs: Long = PLAYABILITY_REQUEST_TIMEOUT_MS,
    private val deadlineMs: Long = PLAYABILITY_LOOKUP_DEADLINE_MS,
    private val onFailure: (tmdbId: Int, error: Exception) -> Unit = { _, _ -> },
    private val tmdbToImdb: suspend (tmdbId: Int, type: String) -> String?,
) {
    private val permits = Semaphore(concurrency)

    suspend fun lookup(tmdbId: Int, type: String): ImdbLookup =
        withTimeoutOrNull(deadlineMs) {
            permits.withPermit {
                withTimeoutOrNull(requestTimeoutMs) { request(tmdbId, type) }
            }
        } ?: ImdbLookup.TimedOut

    private suspend fun request(tmdbId: Int, type: String): ImdbLookup =
        try {
            tmdbToImdb(tmdbId, type)?.let(ImdbLookup::Found) ?: ImdbLookup.None
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            onFailure(tmdbId, error)
            ImdbLookup.None
        }
}
