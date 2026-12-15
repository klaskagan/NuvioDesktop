package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * NUVIO-BUG-140: an addon stream's externalUrl is opened by the system opener, which also starts
 * local programs, network shares and other apps' link handlers. Only web links are offered.
 */
class StreamExternalLinkSchemeTest {

    @Test
    fun externalUrlsThatAreNotWebLinksAreNotOfferedForOpening() {
        val links = listOf(
            "file:///System/Applications/Calculator.app",
            "file://203.0.113.7/share/setup.exe",
            "FILE:///C:/Windows/System32/calc.exe",
            "search-ms:query=x&crumb=location:\\\\203.0.113.7\\share",
            "smb://203.0.113.7/share",
            "ms-settings:privacy",
            "stremio://example.test/manifest.json",
            "javascript:alert(1)",
            "\\\\203.0.113.7\\share\\setup.exe",
            "/Applications/Calculator.app",
            "  file:///etc/hosts",
        )
        val payload = buildString {
            append("{\"streams\":[")
            links.forEachIndexed { index, link ->
                if (index > 0) append(',')
                append("{\"name\":\"4K HDR $index\",\"externalUrl\":\"")
                append(link.replace("\\", "\\\\"))
                append("\"}")
            }
            append("]}")
        }

        val streams = StreamParser.parse(payload, addonName = "Fixture", addonId = "addon:fixture")

        assertEquals(links.size, streams.size)
        streams.zip(links).forEach { (stream, link) ->
            assertNull(stream.externalOpenUrl, "offered for the system opener: $link")
            // The row stays: its click reaches the guarded opener, which shows "could not open".
            assertTrue(stream.shouldOpenExternally, link)
        }
    }

    @Test
    fun onlyHttpAndHttpsAreWebLinks() {
        listOf("https://example.com", "http://example.com/a", "HTTP://EXAMPLE.COM").forEach { assertTrue(isExternalWebLink(it), it) }
        listOf("", "file:///etc/hosts", "httpx://example.com", "http:/example.com", "https:example.com", " https://example.com", "ftp://example.com")
            .forEach { assertFalse(isExternalWebLink(it), it) }
    }

    @Test
    fun webExternalUrlsAreStillOfferedForOpening() {
        listOf(
            "https://example.com/watch",
            "http://example.com/watch?v=1",
            "HTTPS://EXAMPLE.COM/watch",
            "https://go3.lt/watch/movie,vod-123",
        ).forEach { link ->
            val stream = StreamItem(name = "Web", addonName = "Fixture", addonId = "addon:fixture", externalUrl = link)
            assertEquals(link, stream.externalOpenUrl)
            assertTrue(stream.shouldOpenExternally, link)
        }
    }
}
