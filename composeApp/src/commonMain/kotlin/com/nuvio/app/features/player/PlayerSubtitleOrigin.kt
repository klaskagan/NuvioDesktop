package com.nuvio.app.features.player

import com.nuvio.app.features.addons.httpGetTextWithHeaders
import com.nuvio.app.features.addons.httpRequestRaw
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom

/**
 * The stream's headers (a media server's token, an addon stream's Authorization) belong to the
 * stream's own server. A subtitle request carries them only when the subtitle URL has the
 * stream's origin: the same scheme, host and port, as a media server's own sidecar subtitles do.
 * A subtitle from anywhere else is fetched with none of them (NUVIO-BUG-139).
 */
internal fun streamHeadersForSubtitle(
    subtitleUrl: String,
    streamUrl: String?,
    streamHeaders: Map<String, String>,
): Map<String, String> =
    if (streamHeaders.isNotEmpty() && hasSameHttpOrigin(subtitleUrl, streamUrl)) streamHeaders else emptyMap()

/** True when both are http(s) URLs with the same scheme, host and port. Unusual URLs never match. */
internal fun hasSameHttpOrigin(first: String, second: String?): Boolean {
    val firstOrigin = httpOrigin(first) ?: return false
    val secondOrigin = second?.let(::httpOrigin) ?: return false
    return firstOrigin == secondOrigin
}

/** Subtitle files are small; a larger answer is not read as one. */
private const val MAX_SUBTITLE_TEXT_BYTES = 20 * 1024 * 1024
private const val MAX_SUBTITLE_TEXT_REDIRECTS = 5

/**
 * The text of a subtitle, with the stream's headers only on the stream's own origin. While they
 * are sent, redirects are followed here one hop at a time, so they never follow one to another
 * host (an HTTP client keeps custom headers across hosts).
 */
internal suspend fun fetchSubtitleText(
    url: String,
    streamUrl: String?,
    streamHeaders: Map<String, String>,
): String {
    var current = url
    repeat(MAX_SUBTITLE_TEXT_REDIRECTS + 1) {
        val headers = streamHeadersForSubtitle(current, streamUrl, streamHeaders)
        if (headers.isEmpty()) return httpGetTextWithHeaders(url = current, headers = emptyMap())
        val response = httpRequestRaw(
            method = "GET",
            url = current,
            headers = headers,
            body = "",
            followRedirects = false,
            maxResponseBodyBytes = MAX_SUBTITLE_TEXT_BYTES,
        )
        val location = response.headers.entries.firstOrNull { it.key.equals("Location", ignoreCase = true) }?.value
        if (response.status in 300..399 && location != null) {
            current = URLBuilder(current).takeFrom(location).buildString()
            return@repeat
        }
        if (response.status !in 200..299) error("Subtitle request failed: HTTP ${response.status}")
        return response.body
    }
    error("Too many subtitle redirects")
}

internal fun isHttpUrl(url: String): Boolean =
    url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

private data class HttpOrigin(val scheme: String, val host: String, val port: Int)

/**
 * Deliberately strict: user info, backslashes, percent signs or any other character a URL parser
 * could read differently make the URL have no origin, so it never gets the stream's headers.
 */
private fun httpOrigin(url: String): HttpOrigin? {
    val schemeEnd = url.indexOf("://")
    if (schemeEnd <= 0) return null
    val scheme = url.substring(0, schemeEnd).lowercase()
    val defaultPort = when (scheme) {
        "http" -> 80
        "https" -> 443
        else -> return null
    }
    val rest = url.substring(schemeEnd + 3)
    val authorityEnd = rest.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) rest.length else it }
    val authority = rest.substring(0, authorityEnd)
    val host: String
    val portText: String?
    if (authority.startsWith("[")) {
        val close = authority.indexOf(']')
        if (close < 2) return null
        host = authority.substring(0, close + 1)
        if (host.substring(1, host.length - 1).any { !(it.isAsciiHexDigit() || it == ':' || it == '.') }) return null
        val after = authority.substring(close + 1)
        portText = when {
            after.isEmpty() -> null
            after.startsWith(":") -> after.substring(1)
            else -> return null
        }
    } else {
        val colon = authority.indexOf(':')
        host = if (colon < 0) authority else authority.substring(0, colon)
        portText = if (colon < 0) null else authority.substring(colon + 1)
        if (host.isEmpty() || host.any { !(it.isAsciiLetterOrDigit() || it == '.' || it == '-' || it == '_') }) return null
    }
    val port = when (portText) {
        null -> defaultPort
        else -> {
            if (portText.isEmpty() || portText.length > 5 || portText.any { it !in '0'..'9' }) return null
            portText.toInt().takeIf { it in 1..65535 } ?: return null
        }
    }
    return HttpOrigin(scheme, host.lowercase(), port)
}

private fun Char.isAsciiLetterOrDigit(): Boolean = this in 'a'..'z' || this in 'A'..'Z' || this in '0'..'9'

private fun Char.isAsciiHexDigit(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
