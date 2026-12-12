package com.nuvio.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.reels.TrailerReelsScreen
import com.nuvio.app.navigation.DetailRoute
import com.nuvio.app.navigation.NuvioNavigator
import com.nuvio.app.navigation.TrailerReelsRoute

/**
 * Opens Trailer reels on a Home item (the board's Trailer reels pill), or with null from anywhere.
 * Provided by MainAppContent above the tabs; null where the feed isn't available (mobile, tests).
 */
internal val LocalTrailerReelsLauncher = staticCompositionLocalOf<((MetaPreview?) -> Unit)?> { null }

/** The route for opening the feed on [featured] (Home's featured title), or without one. */
internal fun trailerReelsRoute(featured: MetaPreview?): TrailerReelsRoute = TrailerReelsRoute(
    featuredId = featured?.id,
    featuredType = featured?.type,
    featuredName = featured?.name,
    featuredBanner = featured?.banner,
    featuredPoster = featured?.poster,
    featuredDescription = featured?.description,
    featuredRelease = featured?.rawReleaseDate ?: featured?.releaseInfo,
    featuredTmdbId = featured?.let { item ->
        (listOf(item.id) + item.alternateIds).firstOrNull { it.startsWith("tmdb:") }
            ?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull()
    },
)

internal fun TrailerReelsRoute.featuredPreview(): MetaPreview? {
    val id = featuredId ?: return null
    return MetaPreview(
        id = id,
        type = featuredType ?: "movie",
        name = featuredName.orEmpty(),
        banner = featuredBanner,
        poster = featuredPoster,
        description = featuredDescription,
        rawReleaseDate = featuredRelease,
        releaseInfo = featuredRelease?.take(4),
        alternateIds = setOfNotNull(featuredTmdbId?.let { "tmdb:$it" }),
    )
}

@Composable
internal fun TrailerReelsDestination(
    route: TrailerReelsRoute,
    navController: NuvioNavigator,
    onPlay: ContentPlayAction,
) {
    val onBack = rememberGuardedPopBackStack(navController, route)
    val featured = remember(route) { route.featuredPreview() }
    TrailerReelsScreen(
        featured = featured,
        onBack = onBack,
        onPlay = { item ->
            onPlay(item.type, item.id, item.id, item.type, item.name, item.logo, item.poster, item.banner, null, null, null, null, item.description, null)
        },
        onOpenDetails = { item -> navController.navigate(DetailRoute(type = item.type, id = item.id, title = item.name)) },
    )
}
