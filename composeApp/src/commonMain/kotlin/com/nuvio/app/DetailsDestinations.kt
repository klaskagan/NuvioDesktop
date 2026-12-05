package com.nuvio.app

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import com.nuvio.app.features.details.MetaDetailsScreen
import com.nuvio.app.features.details.PersonDetailScreen
import com.nuvio.app.features.details.TmdbEntityBrowseScreen
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.tmdb.TmdbEntityKind
import com.nuvio.app.features.tmdb.TmdbService
import com.nuvio.app.navigation.DetailRoute
import com.nuvio.app.navigation.EntityBrowseRoute
import com.nuvio.app.navigation.NuvioNavigator
import com.nuvio.app.navigation.PersonDetailRoute
import com.nuvio.app.navigation.LocalUseNativeNavigation
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.person_role_creator
import nuvio.composeapp.generated.resources.person_role_director
import nuvio.composeapp.generated.resources.person_role_writer
import org.jetbrains.compose.resources.stringResource
import com.nuvio.app.navigation.PartyRoute
import com.nuvio.app.navigation.SettingsPageRoute
import com.nuvio.app.features.settings.SettingsPage
import nuvio.composeapp.generated.resources.party_title
import nuvio.composeapp.generated.resources.settings_paired_tvs

internal typealias ContentPlayAction = (
    type: String,
    videoId: String,
    parentMetaId: String,
    parentMetaType: String,
    title: String,
    logo: String?,
    poster: String?,
    background: String?,
    seasonNumber: Int?,
    episodeNumber: Int?,
    episodeTitle: String?,
    episodeThumbnail: String?,
    pauseDescription: String?,
    resumePositionMs: Long?,
) -> Unit

@Composable
internal fun rememberOpenMeta(navController: NuvioNavigator): (MetaPreview) -> Unit {
    val scope = rememberCoroutineScope()
    return { preview ->
        scope.launch {
            val resolvedId = if (preview.id.startsWith("tmdb:")) {
                val tmdbId = preview.id.removePrefix("tmdb:").toIntOrNull()
                val resolved = tmdbId?.let {
                    TmdbService.tmdbToImdb(
                        tmdbId = it,
                        mediaType = preview.type,
                    )
                } ?: preview.id
                resolved
            } else {
                preview.id
            }
            navController.openPreview(preview.copy(id = resolvedId))
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun DetailsDestination(
    route: DetailRoute,
    navController: NuvioNavigator,
    onPlay: ContentPlayAction,
    onPlayManually: ContentPlayAction,
    sharedTransitionScope: SharedTransitionScope,
    onDownload: ContentPlayAction? = null,
    onRestartPlayback: ContentPlayAction? = null,
    animatedVisibilityScope: AnimatedVisibilityScope,
) {
    val onBack = rememberGuardedPopBackStack(navController, route)
    if (route.id.startsWith("go3:programme:")) {
        com.nuvio.app.features.go3.Go3EventScreen(route.id, onBack)
        return
    }
    val onOpenMeta = rememberOpenMeta(navController)
    val directorRole = stringResource(Res.string.person_role_director)
    val writerRole = stringResource(Res.string.person_role_writer)
    val creatorRole = stringResource(Res.string.person_role_creator)
    val watchPartyTitle = stringResource(Res.string.party_title)
    val pairedTvsTitle = stringResource(Res.string.settings_paired_tvs)
    MetaDetailsScreen(
        type = route.type,
        id = route.id,
        onBack = onBack,
        onPlay = onPlay,
        onPlayManually = onPlayManually,
        onDownload = onDownload,
        onRestartPlayback = onRestartPlayback,
        onOpenMeta = onOpenMeta,
        onCastClickInTitle = { person, avatarTransitionKey, fromTitle ->
            val tmdbId = person.tmdbId
            if (tmdbId != null && tmdbId > 0) {
                navController.navigate(
                    PersonDetailRoute(
                        personId = tmdbId,
                        personName = person.name,
                        personPhoto = person.photo,
                        castAvatarTransitionKey = avatarTransitionKey,
                        fromTitle = fromTitle,
                        preferCrew = person.role?.let {
                            it.equals("Director", ignoreCase = true) ||
                                it.equals(directorRole, ignoreCase = true) ||
                                it.equals("Writer", ignoreCase = true) ||
                                it.equals(writerRole, ignoreCase = true) ||
                                it.equals("Creator", ignoreCase = true) ||
                                it.equals(creatorRole, ignoreCase = true)
                        } ?: false,
                    ),
                )
            }
        },
        onCompanyClick = { company, entityKind ->
            val tmdbId = company.tmdbId
            if (tmdbId != null && tmdbId > 0) {
                navController.navigate(
                    EntityBrowseRoute(
                        entityKind = entityKind,
                        entityId = tmdbId,
                        entityName = company.name,
                        sourceType = route.type,
                    ),
                )
            }
        },
        onOpenParty = { code -> navController.navigate(PartyRoute(code = code, title = watchPartyTitle)) },
        // Desktop opens Settings → Paired TVs as a tab page under the top bar (a bare route had no
        // top bar, so the only way back was the trackpad swipe).
        onManagePairedTvs = {
            if (navController.desktopHistory != null) {
                navController.openDesktopSettings(SettingsPage.PairedTvs.name, leavePage = true)
            } else {
                navController.navigate(SettingsPageRoute(pageName = SettingsPage.PairedTvs.name, title = pairedTvsTitle))
            }
        },
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
        modifier = Modifier.fillMaxSize(),
    )
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun PersonDestination(
    route: PersonDetailRoute,
    navController: NuvioNavigator,
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
) {
    val onBack = rememberGuardedPopBackStack(navController, route)
    PersonDetailScreen(
        personId = route.personId,
        personName = route.personName,
        initialProfilePhoto = route.personPhoto,
        avatarTransitionKey = route.castAvatarTransitionKey,
        preferCrew = route.preferCrew,
        initialSubview = route.subview,
        fromTitle = route.fromTitle,
        onOpenNativeSubview = if (LocalUseNativeNavigation.current) {
            { subview -> if (navController.currentRoute == route) navController.navigate(route.copy(subview = subview)) }
        } else null,
        onBack = onBack,
        onOpenMeta = rememberOpenMeta(navController),
        sharedTransitionScope = sharedTransitionScope,
        animatedVisibilityScope = animatedVisibilityScope,
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
internal fun EntityDestination(
    route: EntityBrowseRoute,
    navController: NuvioNavigator,
    onPosterLongClick: (PosterActionTarget) -> Unit = {},
) {
    val onBack = rememberGuardedPopBackStack(navController, route)
    if (isDesktop) {
        com.nuvio.app.features.details.TmdbEntityBrowseDesktopScreen(
            entityKind = TmdbEntityKind.fromRouteValue(route.entityKind),
            entityId = route.entityId,
            entityName = route.entityName,
            isTopRoute = navController.currentRoute == route,
            onBack = onBack,
            onOpenMeta = rememberOpenMeta(navController),
            onPosterLongClick = { onPosterLongClick(PosterActionTarget(preview = it)) },
            modifier = Modifier.fillMaxSize(),
        )
        return
    }
    TmdbEntityBrowseScreen(
        entityKind = TmdbEntityKind.fromRouteValue(route.entityKind),
        entityId = route.entityId,
        entityName = route.entityName,
        sourceType = route.sourceType,
        onBack = onBack,
        onOpenMeta = rememberOpenMeta(navController),
        modifier = Modifier.fillMaxSize(),
    )
}
