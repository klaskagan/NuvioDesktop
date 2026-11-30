package com.nuvio.app.features.wetrakr

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.app.core.ui.DialogButton
import com.nuvio.app.core.ui.DialogButtons
import com.nuvio.app.core.ui.DialogButtonStyle
import com.nuvio.app.core.ui.DialogSurface
import nuvio.composeapp.generated.resources.action_cancel
import nuvio.composeapp.generated.resources.we_trakr_drop_action
import nuvio.composeapp.generated.resources.we_trakr_drop_confirm
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.ScreenActivityEffect
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.home.HomeCatalogSection
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.tracking.TrackingMediaReference
import com.nuvio.app.features.tracking.TrackingRefreshIntent
import com.nuvio.app.features.tracking.buildTrackingMediaReference
import com.nuvio.app.features.tracking.parseTrackingExternalIds
import com.nuvio.app.isDesktop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.we_trakr_drop_failed
import nuvio.composeapp.generated.resources.we_trakr_drop_saved
import org.jetbrains.compose.resources.getString

private val titleTypes = setOf("movie", "film", "series", "show", "tv", "anime")

internal class WeTrakrDroppedTitles(projection: WeTrakrProjection) {
    private val movies = HashSet<String>()
    private val shows = HashSet<String>()

    init {
        for (entry in projection.listEntries) {
            if (entry.status != WeTrakrStatus.DROPPED) continue
            val index = if (entry.media.isMovie) movies else shows
            entry.media.ids.aliases().mapTo(index, ::normalizeWeTrakrContentId)
        }
    }

    fun contains(item: MetaPreview): Boolean {
        if (item.calendarCard != null) return false
        val index = when (item.type.lowercase()) {
            "movie", "film" -> movies
            "series", "show", "tv", "anime" -> shows
            else -> return false
        }
        if (index.isEmpty()) return false
        return normalizeWeTrakrContentId(item.id) in index ||
            item.alternateIds.any { normalizeWeTrakrContentId(it) in index }
    }

    fun visible(items: List<MetaPreview>): List<MetaPreview> =
        if (movies.isEmpty() && shows.isEmpty()) items else items.filterNot(::contains)

    fun visible(section: HomeCatalogSection): HomeCatalogSection =
        if (section.calendarState != null || section.target is CatalogTarget.Library) section
        else section.copy(items = visible(section.items))
}

@Composable
internal fun activeWeTrakrDropScope(): WeTrakrAuthScope? {
    if (!isDesktop) return null
    val profile by ProfileRepository.state.collectAsStateWithLifecycle()
    val auth by WeTrakrTracker.authState.collectAsStateWithLifecycle()
    val profileId = profile.activeProfile?.profileIndex ?: ProfileRepository.activeProfileId
    return auth.scope.takeIf {
        auth.isAuthenticated && it.profileId == profileId && it.profileId == ProfileRepository.activeProfileId
    }
}

@Composable
internal fun rememberWeTrakrDroppedFilter(): WeTrakrDroppedTitles? {
    val scope = activeWeTrakrDropScope() ?: return null
    val settings by remember(scope.profileId) {
        HomeCatalogSettingsRepository.snapshot()
        HomeCatalogSettingsRepository.uiState
    }.collectAsStateWithLifecycle()
    if (!settings.hideDroppedTitles) return null
    ScreenActivityEffect(scope) { active ->
        if (active) WeTrakrTracker.sync.refreshAsync(TrackingRefreshIntent.AUTOMATIC)
    }
    val state by WeTrakrTracker.sync.projectionState.collectAsStateWithLifecycle()
    val auth by WeTrakrTracker.authState.collectAsStateWithLifecycle()
    val userId = auth.user?.id?.takeIf { it > 0 }
    return remember(scope, state, userId) {
        state.projection.takeIf { state.scope == scope && userId == it.snapshot.userId }
            ?.let(::WeTrakrDroppedTitles)
    }
}

internal fun MetaPreview.weTrakrDropReference(): TrackingMediaReference? {
    if (calendarCard != null || type.lowercase() !in titleTypes) return null
    val reference = buildTrackingMediaReference(type, id, title = name, releaseInfo = releaseInfo)
    val ids = alternateIds.fold(reference.ids) { ids, alias -> ids.mergeMissing(parseTrackingExternalIds(alias)) }
    return reference.copy(ids = ids)
}

@Composable
internal fun weTrakrDropAction(
    media: TrackingMediaReference?,
    coroutineScope: CoroutineScope,
): (() -> Unit)? {
    val scope = activeWeTrakrDropScope() ?: return null
    if (media == null || media.catalog?.contentType?.lowercase() !in titleTypes) return null
    val state by WeTrakrTracker.sync.projectionState.collectAsStateWithLifecycle()
    val target = remember(media, state, scope) { WeTrakrTracker.writes.resolve(media) } ?: return null
    if (WeTrakrTracker.writes.currentStatus(target) == WeTrakrStatus.DROPPED) return null
    return {
        coroutineScope.launch {
            if (ProfileRepository.activeProfileId != scope.profileId) return@launch
            val saved = try {
                WeTrakrTracker.writes.markDropped(scope, media)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                false
            }
            if (WeTrakrTracker.authState.value.scope == scope &&
                ProfileRepository.activeProfileId == scope.profileId
            ) {
                NuvioToastController.show(getString(if (saved) Res.string.we_trakr_drop_saved else Res.string.we_trakr_drop_failed))
            }
        }
    }
}

@Composable
internal fun rememberWeTrakrDropConfirmation(contentKey: Any? = null): (() -> Unit) -> Unit {
    val scope = activeWeTrakrDropScope()
    var pending by remember(scope, contentKey) { mutableStateOf<(() -> Unit)?>(null) }
    pending?.let { confirm ->
        DialogSurface(
            onDismissRequest = { pending = null },
            title = stringResource(Res.string.we_trakr_drop_action),
        ) {
            Text(stringResource(Res.string.we_trakr_drop_confirm))
            DialogButtons {
                DialogButton(
                    text = stringResource(Res.string.action_cancel),
                    onClick = { pending = null },
                )
                DialogButton(
                    text = stringResource(Res.string.we_trakr_drop_action),
                    style = DialogButtonStyle.Primary,
                    onClick = {
                        pending = null
                        confirm()
                    },
                )
            }
        }
    }
    return { pending = it }
}
