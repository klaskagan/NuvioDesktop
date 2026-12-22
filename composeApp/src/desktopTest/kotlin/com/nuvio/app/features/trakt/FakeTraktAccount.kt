package com.nuvio.app.features.trakt

import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.watchprogress.WatchProgressSourceCoordinator
import com.nuvio.app.testing.FakeDesktopHttp
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** A signed-in Trakt test profile whose requests are answered in memory and counted. */
internal class FakeTraktAccount(private val profileId: Int) : AutoCloseable {
    @Volatile var watchedAt = "2026-12-01T10:00:00.000Z"
    @Volatile var watchlistedAt = "2026-12-01T10:00:00.000Z"
    @Volatile var droppedAt = "2026-12-01T10:00:00.000Z"
    @Volatile var activitiesFail = false
    @Volatile var droppedShowsFail = false
    /** Holds the "has anything changed" answer open until released. */
    @Volatile var activitiesGate: CountDownLatch? = null

    private val profileField = ProfileRepository.javaClass.getDeclaredField("activeProfileIndex").apply { isAccessible = true }
    private val originalProfile = profileField.getInt(ProfileRepository)
    private val originalCredentials = TraktAuthRepository.credentialsConfigured

    private val http = FakeDesktopHttp { request, _ ->
        when {
            request.url.host != "api.trakt.tv" -> null
            request.url.encodedPath == "/users/hidden/dropped" && droppedShowsFail -> null
            request.url.encodedPath != ACTIVITIES -> "[]"
            activitiesGate?.await(10, TimeUnit.SECONDS) == false -> null
            activitiesFail -> null
            else -> """{"all":"$watchedAt",
                "movies":{"watched_at":"$watchedAt","paused_at":"2026-11-01T10:00:00.000Z","watchlisted_at":"$watchlistedAt"},
                "episodes":{"watched_at":"2026-11-01T10:00:00.000Z","paused_at":"2026-11-01T10:00:00.000Z"},
                "shows":{"watchlisted_at":"2026-11-01T10:00:00.000Z","hidden_at":"2026-11-01T10:00:00.000Z","dropped_at":"$droppedAt"},
                "lists":{"liked_at":"2026-11-01T10:00:00.000Z","updated_at":"2026-11-01T10:00:00.000Z"},
                "watchlist":{"updated_at":"$watchlistedAt"}}"""
        }
    }

    init {
        // A source observer left running by another test would refresh this account on its own.
        WatchProgressSourceCoordinator.clearLocalState()
        profileField.setInt(ProfileRepository, profileId)
        TraktAuthRepository.credentialsConfigured = { true }
        val now = System.currentTimeMillis() / 1_000
        TraktAuthStorage.savePayload(
            profileId,
            """{"accessToken":"test-$profileId","refreshToken":"test","createdAt":$now,"expiresIn":604800}""",
        )
        TraktAuthRepository.onProfileChanged(profileId)
        clear()
    }

    val checks: Int get() = traktPaths().count { it == ACTIVITIES }

    /** Every Trakt request apart from the small "has anything changed" one. */
    val downloads: List<String> get() = traktPaths().filter { it != ACTIVITIES }

    fun clear() = http.requests.clear()

    private fun traktPaths() = http.requests.filter { it.url.host == "api.trakt.tv" }.map { it.url.encodedPath }

    override fun close() {
        WatchProgressSourceCoordinator.clearLocalState()
        TraktLibraryRepository.clearLocalState()
        TraktProgressRepository.clearLocalState()
        TraktAuthStorage.removeProfile(profileId)
        TraktAuthRepository.clearLocalState()
        TraktAuthRepository.credentialsConfigured = originalCredentials
        profileField.setInt(ProfileRepository, originalProfile)
        http.close()
    }

    private companion object {
        const val ACTIVITIES = "/sync/last_activities"
    }
}

/** Moves a repository's private "when did I last…" time back, in place of waiting. */
internal fun rewind(owner: Any, field: String, byMs: Long) {
    owner.javaClass.getDeclaredField(field).apply {
        isAccessible = true
        setLong(owner, getLong(owner) - byMs)
    }
}
