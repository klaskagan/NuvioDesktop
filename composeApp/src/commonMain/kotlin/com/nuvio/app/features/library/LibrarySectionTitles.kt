package com.nuvio.app.features.library

import androidx.compose.runtime.Composable
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.home_tab_movies
import nuvio.composeapp.generated.resources.home_tab_shows
import nuvio.composeapp.generated.resources.library_status_completed
import nuvio.composeapp.generated.resources.library_status_dropped
import nuvio.composeapp.generated.resources.library_status_on_hold
import nuvio.composeapp.generated.resources.library_status_paused
import nuvio.composeapp.generated.resources.library_status_planning
import nuvio.composeapp.generated.resources.library_status_waiting
import nuvio.composeapp.generated.resources.library_status_watched
import nuvio.composeapp.generated.resources.library_status_plan_to_watch
import nuvio.composeapp.generated.resources.library_status_watching
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private val librarySectionTitleResources: Map<String, StringResource> = mapOf(
    // Local Library groups by content type; without these the raw type showed as "Movie" (NUVIO-BUG-90).
    "movie" to Res.string.home_tab_movies,
    "series" to Res.string.home_tab_shows,
    "tv" to Res.string.home_tab_shows,
    "simkl:status:watching" to Res.string.library_status_watching,
    "simkl:status:plantowatch" to Res.string.library_status_plan_to_watch,
    "simkl:status:hold" to Res.string.library_status_on_hold,
    "simkl:status:completed" to Res.string.library_status_completed,
    "simkl:status:dropped" to Res.string.library_status_dropped,
    "wetrakr:status:planning" to Res.string.library_status_planning,
    "wetrakr:status:watching" to Res.string.library_status_watching,
    "wetrakr:status:waiting" to Res.string.library_status_waiting,
    "wetrakr:status:watched" to Res.string.library_status_watched,
    "wetrakr:status:paused" to Res.string.library_status_paused,
    "wetrakr:status:dropped" to Res.string.library_status_dropped,
)

@Composable
internal fun localizedLibrarySectionTitle(type: String, fallback: String): String =
    librarySectionTitleResources[type]?.let { stringResource(it) } ?: fallback

@Composable
internal fun rememberLibrarySectionTitleResolver(): (type: String, fallback: String) -> String {
    val titles = librarySectionTitleResources.mapValues { (_, resource) -> stringResource(resource) }
    return { type, fallback -> titles[type] ?: fallback }
}
