package com.nuvio.app.features.player

import androidx.compose.ui.Modifier
import com.nuvio.app.features.party.PartyApi
import com.nuvio.app.features.party.PartyStream
import com.nuvio.app.features.servers.ServerConnection
import com.nuvio.app.features.servers.ServerItemRef
import com.nuvio.app.features.servers.ServerLibrary
import com.nuvio.app.features.servers.ServerMediaKind
import com.nuvio.app.features.servers.ServerPlayMethod
import com.nuvio.app.features.servers.ServerPlaybackRequest
import com.nuvio.app.features.servers.ServerPlaybackSession
import com.nuvio.app.features.servers.ServerPlaybackTarget
import com.nuvio.app.features.servers.ServerPlayerCapabilities
import com.nuvio.app.features.servers.ServerSession
import com.nuvio.app.features.servers.emby.EmbyProvider
import com.nuvio.app.features.servers.jellyfin.JellyfinProvider
import com.nuvio.app.features.servers.mediabrowser.TestHttp
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamProxyHeaders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * NUVIO-BUG-138: a stream played from a media server (Jellyfin, Emby, Plex, Silo) is never
 * offered to watch party members, because its link or headers sign in to the host's server.
 */
class PlayerPartyStreamShareTest {
    private val token = "host-server-token"
    private val target = ServerPlaybackTarget(ServerItemRef("c1", "i1"), mediaSourceId = "ms1")
    private val mediaSourceResponse = """{"PlaySessionId": "ps1", "MediaSources": [{"Id": "ms1", "SupportsDirectPlay": true}]}"""
    private val transcodeResponse = """{"PlaySessionId": "ps1", "MediaSources": [{"Id": "ms1", "TranscodingUrl": "/videos/i1/master.m3u8?x=1"}]}"""

    private fun session(providerId: String) = ServerSession(
        connection = ServerConnection(
            id = "c1", providerId = providerId, name = "Home", address = "https://media.example.com",
            remoteServerId = "s1", remoteUserId = "u1", userName = "viewer", credentialRef = "k1",
            libraries = listOf(ServerLibrary("lib1", "Movies", ServerMediaKind.MOVIE)),
        ),
        token = token,
    )

    private fun request(allowDirectPlay: Boolean = true) =
        ServerPlaybackRequest(target, ServerPlayerCapabilities(directPlayAll = true, allowDirectPlay = allowDirectPlay))

    /** The player's state after ServerPlayback.prepare hands it a server stream. */
    private fun playing(playback: ServerPlaybackSession): PlayerScreenRuntime {
        val serverStream = StreamItem(name = "Home", url = null, addonName = "Home", addonId = "server:c1", serverTarget = target)
        val prepared = serverStream.copy(
            url = playback.url,
            behaviorHints = serverStream.behaviorHints.copy(
                proxyHeaders = playback.headers.takeIf { it.isNotEmpty() }?.let { StreamProxyHeaders(request = it) },
            ),
        )
        return PlayerScreenRuntime(args()).apply {
            activeStream = prepared
            activeSourceUrl = playback.url
            activeSourceHeaders = playback.headers
        }
    }

    private fun assertNotShared(runtime: PlayerScreenRuntime) {
        val shared = runtime.currentPartyStream()
        assertNoServerCredential(shared)
        assertNull(shared, "A media server stream must not be shared with party members")
    }

    private fun assertNoServerCredential(stream: PartyStream?) {
        val payload = stream?.let { PartyApi.json.encodeToString(PartyStream.serializer(), it) }.orEmpty()
        for (name in listOf("api_key", "ApiKey", "X-Plex-Token", token)) {
            assertFalse(payload.contains(name), "Party message carries $name: $payload")
        }
    }

    @Test
    fun jellyfinDirectPlayIsNotShared() = runTest {
        val http = TestHttp { mediaSourceResponse }
        assertNotShared(playing(JellyfinProvider(http.client).preparePlayback(session("jellyfin"), request())))
    }

    @Test
    fun jellyfinConversionIsNotShared() = runTest {
        val http = TestHttp { transcodeResponse }
        assertNotShared(playing(JellyfinProvider(http.client).preparePlayback(session("jellyfin"), request(allowDirectPlay = false))))
    }

    @Test
    fun embyDirectPlayIsNotShared() = runTest {
        val http = TestHttp { mediaSourceResponse }
        assertNotShared(playing(EmbyProvider(http.client).preparePlayback(session("emby"), request())))
    }

    @Test
    fun serverStreamsSignedInThroughHeadersOrTheLinkAreNotShared() {
        fun playback(url: String, headers: Map<String, String>) = ServerPlaybackSession(
            target = target, mediaSourceId = "ms1", url = url, headers = headers,
            subtitles = emptyList(), playSessionId = "ps1", playMethod = ServerPlayMethod.DIRECT_PLAY,
        )
        assertNotShared(playing(playback("https://media.example.com/library/parts/1/file.mkv", mapOf("X-Plex-Token" to token))))
        assertNotShared(playing(playback("https://media.example.com/library/parts/1/file.mkv?X-Plex-Token=$token", emptyMap())))
        assertNotShared(playing(playback("https://media.example.com/stream/1", emptyMap())))
    }

    @Test
    fun addonStreamsAreStillShared() {
        val runtime = PlayerScreenRuntime(args()).apply {
            activeStream = StreamItem(name = "TB HD", url = "https://cdn.example.com/movie.mkv", addonName = "Addon", addonId = "addon:1")
            activeSourceUrl = "https://cdn.example.com/movie.mkv"
            activeSourceHeaders = mapOf("Referer" to "https://example.com")
        }
        val shared = assertNotNull(runtime.currentPartyStream())
        assertEquals("https://cdn.example.com/movie.mkv", shared.url)
        assertEquals(mapOf("Referer" to "https://example.com"), shared.headers)
        assertNoServerCredential(shared)
    }

    private fun args() = PlayerScreenArgs(
        profileId = 1,
        title = "Title",
        sourceUrl = "https://example.com/video.mp4",
        sourceAudioUrl = null,
        sourceHeaders = emptyMap(),
        sourceResponseHeaders = emptyMap(),
        streamType = null,
        providerName = "Provider",
        streamTitle = "Source",
        streamSubtitle = null,
        initialBingeGroup = null,
        pauseDescription = null,
        onBack = {},
        onOpenInExternalPlayer = null,
        onOpenExternalUrl = null,
        modifier = Modifier,
        logo = null,
        poster = null,
        background = null,
        seasonNumber = null,
        episodeNumber = null,
        episodeTitle = null,
        episodeThumbnail = null,
        contentType = "movie",
        videoId = "tt1234567",
        parentMetaId = "tt1234567",
        parentMetaType = "movie",
        providerAddonId = null,
        torrentInfoHash = null,
        torrentFileIdx = null,
        torrentFilename = null,
        torrentTrackers = emptyList(),
        initialPositionMs = 0L,
        initialProgressFraction = null,
        subtitleExtras = null,
    )
}
