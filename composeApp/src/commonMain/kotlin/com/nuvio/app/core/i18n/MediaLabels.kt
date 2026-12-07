package com.nuvio.app.core.i18n

import androidx.compose.runtime.Composable
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.media_anime
import nuvio.composeapp.generated.resources.media_movie
import nuvio.composeapp.generated.resources.media_series_single
import nuvio.composeapp.generated.resources.person_career_acting
import nuvio.composeapp.generated.resources.person_career_creator
import nuvio.composeapp.generated.resources.person_career_crew
import nuvio.composeapp.generated.resources.person_career_directing
import nuvio.composeapp.generated.resources.person_career_production
import nuvio.composeapp.generated.resources.person_career_self
import nuvio.composeapp.generated.resources.person_career_writing
import nuvio.composeapp.generated.resources.tmdb_genre_action
import nuvio.composeapp.generated.resources.tmdb_genre_action_adventure
import nuvio.composeapp.generated.resources.tmdb_genre_adventure
import nuvio.composeapp.generated.resources.tmdb_genre_animation
import nuvio.composeapp.generated.resources.tmdb_genre_comedy
import nuvio.composeapp.generated.resources.tmdb_genre_crime
import nuvio.composeapp.generated.resources.tmdb_genre_documentary
import nuvio.composeapp.generated.resources.tmdb_genre_drama
import nuvio.composeapp.generated.resources.tmdb_genre_family
import nuvio.composeapp.generated.resources.tmdb_genre_fantasy
import nuvio.composeapp.generated.resources.tmdb_genre_history
import nuvio.composeapp.generated.resources.tmdb_genre_horror
import nuvio.composeapp.generated.resources.tmdb_genre_kids
import nuvio.composeapp.generated.resources.tmdb_genre_music
import nuvio.composeapp.generated.resources.tmdb_genre_mystery
import nuvio.composeapp.generated.resources.tmdb_genre_news
import nuvio.composeapp.generated.resources.tmdb_genre_reality
import nuvio.composeapp.generated.resources.tmdb_genre_romance
import nuvio.composeapp.generated.resources.tmdb_genre_sci_fi_fantasy
import nuvio.composeapp.generated.resources.tmdb_genre_science_fiction
import nuvio.composeapp.generated.resources.tmdb_genre_soap
import nuvio.composeapp.generated.resources.tmdb_genre_talk
import nuvio.composeapp.generated.resources.tmdb_genre_thriller
import nuvio.composeapp.generated.resources.tmdb_genre_tv_movie
import nuvio.composeapp.generated.resources.tmdb_genre_war
import nuvio.composeapp.generated.resources.tmdb_genre_war_politics
import nuvio.composeapp.generated.resources.tmdb_genre_western
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * Genre names arrive from addons and TMDB in English ("Drama", "Sci-Fi"). Known ones show in the
 * app language; unknown ones (an addon's own genre) stay as they came.
 */
private val genreLabels: Map<String, StringResource> = mapOf(
    "action" to Res.string.tmdb_genre_action,
    "adventure" to Res.string.tmdb_genre_adventure,
    "animation" to Res.string.tmdb_genre_animation,
    "comedy" to Res.string.tmdb_genre_comedy,
    "crime" to Res.string.tmdb_genre_crime,
    "documentary" to Res.string.tmdb_genre_documentary,
    "drama" to Res.string.tmdb_genre_drama,
    "family" to Res.string.tmdb_genre_family,
    "fantasy" to Res.string.tmdb_genre_fantasy,
    "history" to Res.string.tmdb_genre_history,
    "horror" to Res.string.tmdb_genre_horror,
    "music" to Res.string.tmdb_genre_music,
    "mystery" to Res.string.tmdb_genre_mystery,
    "romance" to Res.string.tmdb_genre_romance,
    "science fiction" to Res.string.tmdb_genre_science_fiction,
    "sci-fi" to Res.string.tmdb_genre_science_fiction,
    "tv movie" to Res.string.tmdb_genre_tv_movie,
    "thriller" to Res.string.tmdb_genre_thriller,
    "war" to Res.string.tmdb_genre_war,
    "western" to Res.string.tmdb_genre_western,
    "action & adventure" to Res.string.tmdb_genre_action_adventure,
    "kids" to Res.string.tmdb_genre_kids,
    "news" to Res.string.tmdb_genre_news,
    "reality" to Res.string.tmdb_genre_reality,
    "reality-tv" to Res.string.tmdb_genre_reality,
    "sci-fi & fantasy" to Res.string.tmdb_genre_sci_fi_fantasy,
    "soap" to Res.string.tmdb_genre_soap,
    "talk" to Res.string.tmdb_genre_talk,
    "talk-show" to Res.string.tmdb_genre_talk,
    "war & politics" to Res.string.tmdb_genre_war_politics,
)

internal fun genreLabelRes(name: String): StringResource? = genreLabels[name.trim().lowercase()]

/** [name] in the app language when it is a known genre, otherwise unchanged. */
@Composable
fun localizedGenre(name: String): String = genreLabelRes(name)?.let { stringResource(it) } ?: name

/** One title's kind ("Movie", "Series"), not a catalog of them: ru "Сериал", not "Сериалы". */
@Composable
fun localizedTypeSingular(type: String): String = when (type.trim().lowercase()) {
    "movie" -> stringResource(Res.string.media_movie)
    "series", "tv", "show" -> stringResource(Res.string.media_series_single)
    "anime" -> stringResource(Res.string.media_anime)
    else -> type.replaceFirstChar(Char::uppercase)
}

/** [localizedGenre] for code outside composition (meta lines built as plain strings). */
fun genreDisplayName(name: String): String =
    genreLabelRes(name)?.let { res -> runCatching { runBlocking { getString(res) } }.getOrNull() } ?: name

/** [localizedTypeSingular] for code outside composition. */
fun typeSingularLabel(type: String): String {
    val res = when (type.trim().lowercase()) {
        "movie" -> Res.string.media_movie
        "series", "tv", "show" -> Res.string.media_series_single
        "anime" -> Res.string.media_anime
        else -> return type.replaceFirstChar(Char::uppercase)
    }
    return runCatching { runBlocking { getString(res) } }.getOrDefault(type.replaceFirstChar(Char::uppercase))
}

/** TMDB's known_for_department ("Acting", "Directing", "Sound"…) in the app language; other crew jobs read as Crew. */
fun departmentDisplayName(department: String): String {
    val res = when (department.trim().lowercase()) {
        "acting" -> Res.string.person_career_acting
        "directing" -> Res.string.person_career_directing
        "writing" -> Res.string.person_career_writing
        "production" -> Res.string.person_career_production
        "creator" -> Res.string.person_career_creator
        "self" -> Res.string.person_career_self
        "crew", "sound", "camera", "editing", "art", "visual effects", "costume & make-up", "lighting" -> Res.string.person_career_crew
        else -> return department
    }
    return runCatching { runBlocking { getString(res) } }.getOrDefault(department)
}
