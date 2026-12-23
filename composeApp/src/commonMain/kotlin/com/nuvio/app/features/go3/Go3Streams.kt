package com.nuvio.app.features.go3

import com.nuvio.app.features.details.MetaDetails
import com.nuvio.app.features.details.MetaDetailsRepository
import com.nuvio.app.features.servers.ServerStreamSource
import com.nuvio.app.features.streams.StreamItem
import kotlinx.coroutines.CancellationException
import kotlin.math.abs

/** A film or series in Go3's public catalogue, as the title index keeps it. */
data class Go3Title(
    val id: Long,
    val series: Boolean,
    val slug: String,
    val title: String,
    val originalTitle: String,
    val year: Int?,
    val durationSeconds: Int?,
    /** Go3 marks a title not payable when every account may watch it. */
    val free: Boolean = false,
)

/** What Nuvio knows about the item whose sources are wanted. */
data class Go3TitleRequest(
    val series: Boolean,
    val name: String,
    val year: Int?,
    val runtimeMinutes: Int?,
    val season: Int?,
    val episode: Int?,
)

/**
 * Go3 films and series as a source group in the Sources sheet, beside the media servers.
 * The desktop installs [finder]; it matches the title in Go3's catalogue and returns only what
 * the signed-in account can play. Picking the row opens the title in the Go3 window.
 */
internal object Go3Streams {
    const val GROUP_ID = "go3"
    const val GROUP_NAME = "Go3"

    var finder: (suspend (Go3TitleRequest) -> List<StreamItem>)? = null

    fun source(
        type: String,
        videoId: String,
        season: Int?,
        episode: Int?,
        meta: suspend (String, String) -> MetaDetails? = ::metaFor,
    ): ServerStreamSource? {
        val find = finder ?: return null
        val series = when (type) {
            "movie" -> false
            "series", "tv" -> true
            else -> return null
        }
        val parts = videoId.split(':')
        val parentSize = if (videoId.startsWith("tt")) 1 else 2
        val parentId = parts.take(parentSize).joinToString(":")
        val position = parts.drop(parentSize).mapNotNull { it.toIntOrNull() }
        val requestedSeason = if (series) season ?: position.getOrNull(0) ?: return null else null
        val requestedEpisode = if (series) episode ?: position.getOrNull(1) ?: return null else null
        return ServerStreamSource(GROUP_ID, GROUP_NAME, preferred = false) {
            val details = meta(type, parentId) ?: return@ServerStreamSource emptyList()
            find(
                Go3TitleRequest(
                    series = series,
                    name = details.name,
                    year = (details.releaseInfo ?: details.releaseDate)?.let { YEAR.find(it)?.value?.toIntOrNull() },
                    runtimeMinutes = details.runtime?.let { DIGITS.find(it)?.value?.toIntOrNull() },
                    season = requestedSeason,
                    episode = requestedEpisode,
                ),
            )
        }
    }

    /** Whether Go3 would be asked for this item: a film, or an episode of a series. */
    fun canSource(type: String, videoId: String): Boolean =
        source(type, videoId, season = null, episode = null, meta = { _, _ -> null }) != null

    private suspend fun metaFor(type: String, id: String): MetaDetails? =
        MetaDetailsRepository.peek(type, id) ?: try {
            MetaDetailsRepository.fetch(type, id)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            null
        }

    private val YEAR = Regex("""(?:19|20)\d{2}""")
    private val DIGITS = Regex("""\d+""")
}

/** Picks the Go3 title that is the requested film or series, or none when it is not certain. */
internal object Go3TitleMatcher {
    fun match(request: Go3TitleRequest, titles: List<Go3Title>): Go3Title? {
        val wanted = normalize(request.name).ifBlank { return null }
        val named = titles.filter { it.series == request.series }
            .filter { normalize(it.originalTitle) == wanted || normalize(it.title) == wanted }
        if (named.isEmpty()) return null
        val year = request.year
        // A remake shares its name (Halloween 1978, 2007, 2018), so a film's year must agree.
        // Go3 dates a series by a season that is not always the first, so it gets more room.
        val tolerance = if (request.series) 2 else 1
        val dated = if (year == null) named else named.filter { title -> title.year?.let { abs(it - year) <= tolerance } ?: false }
        val candidates = dated.ifEmpty {
            if (year == null || request.series) named.takeIf { it.size == 1 }.orEmpty() else emptyList()
        }
        if (candidates.size <= 1) return candidates.firstOrNull()
        val closest = candidates.sortedBy { title -> year?.let { y -> title.year?.let { abs(it - y) } } ?: Int.MAX_VALUE }
        val runtime = request.runtimeMinutes
        if (runtime != null && !request.series) {
            closest.firstOrNull { title -> title.durationSeconds?.let { abs(it / 60 - runtime) <= 6 } == true }?.let { return it }
        }
        return closest.first()
    }

    /** Case, accents, punctuation, "&"/"and", a leading "The" and a trailing "(2024)" don't count. */
    fun normalize(name: String): String {
        val text = name.lowercase()
            .replace(TRAILING_YEAR, "")
            .replace("&", " and ")
        val plain = buildString {
            for (char in text) {
                val base = ACCENTS[char] ?: char
                append(if (base.isLetterOrDigit()) base else ' ')
            }
        }
        return plain.split(' ').filter { it.isNotBlank() }
            .let { words -> if (words.size > 1 && words.first() == "the") words.drop(1) else words }
            .joinToString(" ")
    }

    private val TRAILING_YEAR = Regex("""\s*\((?:19|20)\d{2}\)\s*$""")
    private val ACCENTS: Map<Char, Char> = buildMap {
        "àáâãäåāąă".forEach { put(it, 'a') }
        "çćčĉ".forEach { put(it, 'c') }
        "ďđ".forEach { put(it, 'd') }
        "èéêëēėęě".forEach { put(it, 'e') }
        "ģğ".forEach { put(it, 'g') }
        "ìíîïīįı".forEach { put(it, 'i') }
        "ķ".forEach { put(it, 'k') }
        "ļłľ".forEach { put(it, 'l') }
        "ñńņň".forEach { put(it, 'n') }
        "òóôõöøō".forEach { put(it, 'o') }
        "ŕř".forEach { put(it, 'r') }
        "śšşș".forEach { put(it, 's') }
        "ťţț".forEach { put(it, 't') }
        "ùúûüūůųű".forEach { put(it, 'u') }
        "ýÿ".forEach { put(it, 'y') }
        "źžż".forEach { put(it, 'z') }
    }
}
