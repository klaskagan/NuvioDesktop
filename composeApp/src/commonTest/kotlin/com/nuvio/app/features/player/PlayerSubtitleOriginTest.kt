package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** NUVIO-BUG-139: the stream's headers go with a subtitle request only on the stream's own origin. */
class PlayerSubtitleOriginTest {
    private val stream = "https://plex.example.com:32400/library/parts/1/file.mkv?X-Plex-Token=t"

    @Test
    fun sameSchemeHostAndPortIsTheSameOrigin() {
        assertTrue(hasSameHttpOrigin("https://plex.example.com:32400/library/streams/9", stream))
        assertTrue(hasSameHttpOrigin("https://PLEX.example.com:32400/sub.srt", stream))
        assertTrue(hasSameHttpOrigin("https://silo.example/sub.vtt", "https://silo.example:443/video"))
        assertTrue(hasSameHttpOrigin("http://127.0.0.1:8080/a", "http://127.0.0.1:8080/b"))
        assertTrue(hasSameHttpOrigin("http://[::1]:8080/a", "http://[::1]:8080/b"))
    }

    @Test
    fun anotherHostSchemeOrPortIsAnotherOrigin() {
        assertFalse(hasSameHttpOrigin("https://subs.example.org/sub.srt", stream))
        assertFalse(hasSameHttpOrigin("http://plex.example.com:32400/sub.srt", stream))
        assertFalse(hasSameHttpOrigin("https://plex.example.com/sub.srt", stream))
        assertFalse(hasSameHttpOrigin("https://plex.example.com.evil.example:32400/sub.srt", stream))
        assertFalse(hasSameHttpOrigin("https://plex.example.com:32400/sub.srt", null))
    }

    @Test
    fun unusualUrlsNeverMatch() {
        assertFalse(hasSameHttpOrigin("https://plex.example.com:32400@subs.example.org/sub.srt", stream))
        assertFalse(hasSameHttpOrigin("https://user@plex.example.com:32400/sub.srt", stream))
        assertFalse(hasSameHttpOrigin("https://plex.example.com:32400\\@subs.example.org/sub.srt", stream))
        assertFalse(hasSameHttpOrigin("https://plex.example.com%2esubs.example.org:32400/", stream))
        assertFalse(hasSameHttpOrigin("ftp://plex.example.com:32400/sub.srt", "ftp://plex.example.com:32400/v"))
        assertFalse(hasSameHttpOrigin("/library/streams/9", stream))
        assertFalse(hasSameHttpOrigin("https://plex.example.com:99999/sub.srt", "https://plex.example.com:99999/v"))
    }

    @Test
    fun streamHeadersAreGivenOnlyToTheStreamsOrigin() {
        val headers = mapOf("X-Plex-Token" to "t")
        assertEquals(headers, streamHeadersForSubtitle("https://plex.example.com:32400/sub.srt", stream, headers))
        assertEquals(emptyMap(), streamHeadersForSubtitle("https://subs.example.org/sub.srt", stream, headers))
    }
}
