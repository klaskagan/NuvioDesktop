package com.nuvio.app.features.trakt

import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.testing.FakeDesktopHttp

/** A signed-in Trakt test profile whose requests are answered in memory and counted. */
internal class FakeTraktAccount(private val profileId: Int) : AutoCloseable {
    @Volatile var watchedAt = "2026-12-01T10:00:00.000Z"
    @Volatile var watchlistedAt = "2026-12-01T10:00:00.000Z"
    @Volatile var droppedAt = "2026-12-01T10:00:00.000Z"
    @Volatile var activitiesFail = false

    private val profileField = ProfileRepository.javaClass.getDeclaredField("activeProfileIndex").apply { isAccessible = true }
    private val originalProfile = profileField.getInt(ProfileRepository)
    private val originalCredentials = TraktAuthRepository.credentialsConfigured

    private val http = FakeDesktopHttp { request, _ ->
        when {
            request.url.host != "api.trakt.tv" -> null
            request.url.encodedPath != ACTIVITIES -> "[]"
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
