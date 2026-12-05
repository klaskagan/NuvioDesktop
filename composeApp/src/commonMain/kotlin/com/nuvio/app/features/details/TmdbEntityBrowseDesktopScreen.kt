package com.nuvio.app.features.details

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.RedesignTightTracking
import com.nuvio.app.core.ui.TrimmedLogoState
import com.nuvio.app.core.ui.containedScroll
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.core.ui.rememberTrimmedLogo
import com.nuvio.app.features.details.components.BoardAnchoredPopover
import com.nuvio.app.features.details.components.BoardPopoverPanel
import com.nuvio.app.features.details.components.BoardPopoverPlacement
import com.nuvio.app.features.details.components.ProductionChipBackground
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.search.DiscoveryKind
import com.nuvio.app.features.search.SearchDiscovery
import com.nuvio.app.features.search.SearchDiscoverySession
import com.nuvio.app.features.search.SearchScope
import com.nuvio.app.features.search.TagBrandPage
import com.nuvio.app.features.search.TagScopes
import com.nuvio.app.features.tmdb.TmdbEntityHeader
import com.nuvio.app.features.tmdb.TmdbEntityKind
import com.nuvio.app.features.tmdb.TmdbMetadataService
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.details_browse_kind_company
import nuvio.composeapp.generated.resources.details_browse_kind_network
import nuvio.composeapp.generated.resources.entity_browse_about
import nuvio.composeapp.generated.resources.entity_browse_title_count
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The loaded pages of the companies and networks opened last, so returning from a title shows the
 * page as it was left. Only the last few are kept: every Details page links to several of them.
 */
internal object EntityBrowseSessions {
    private const val KEPT = 8
    private val sessions = LinkedHashMap<String, SearchDiscoverySession>()

    /** [freshVisit] closes a row's grid left open last time, as on the streaming service page. */
    fun sessionFor(key: String, selection: SearchDiscovery, freshVisit: Boolean): SearchDiscoverySession {
        val session = sessions.remove(key) ?: SearchDiscoverySession().also { it.select(selection) }
        sessions[key] = session
        while (sessions.size > KEPT) sessions.remove(sessions.keys.first())
        if (freshVisit) session.view = null
        return session
    }

    fun clear() = sessions.clear()
}

/** The Search tag that loads a company's or a network's titles. */
internal fun entityBrowseDiscovery(entityKind: TmdbEntityKind, entityId: Int, entityName: String) = SearchDiscovery(
    kind = if (entityKind == TmdbEntityKind.NETWORK) DiscoveryKind.Network else DiscoveryKind.Studio,
    name = entityName,
    value = entityId.toString(),
)

/** "Production Company · Burbank, California · US · 1,204 titles": what is known so far, in that order. */
internal fun entityBrowseFacts(kindLabel: String, header: TmdbEntityHeader?, titleCount: String?): String = listOfNotNull(
    kindLabel,
    header?.secondaryLabel?.takeIf { it.isNotBlank() },
    header?.originCountry?.takeIf { it.isNotBlank() },
    titleCount,
).joinToString(" · ")

/**
 * A production company's or TV network's page on desktop, opened from Details' logos. It is the
 * streaming service page ([TagBrandPage]) with the company's logo, name and facts above the hero.
 * Phones and tablets keep [TmdbEntityBrowseScreen].
 */
@Composable
internal fun TmdbEntityBrowseDesktopScreen(
    entityKind: TmdbEntityKind,
    entityId: Int,
    entityName: String,
    isTopRoute: Boolean,
    onBack: () -> Unit,
    onOpenMeta: (MetaPreview) -> Unit,
    onPosterLongClick: ((MetaPreview) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val key = "${entityKind.routeValue}:$entityId"
    val selection = remember(key, entityName) { entityBrowseDiscovery(entityKind, entityId, entityName) }
    // Saved with this back-stack entry: false only on a fresh visit, true when returning from a title.
    var entered by rememberSaveable(key) { mutableStateOf(false) }
    val session = remember(selection) {
        EntityBrowseSessions.sessionFor(key, selection, freshVisit = !entered).also { entered = true }
    }
    var header by remember(key) { mutableStateOf<TmdbEntityHeader?>(null) }
    var titleCount by remember(key) { mutableStateOf<Int?>(null) }
    LaunchedEffect(key) { header = TmdbMetadataService.entityHeader(entityKind, entityId, entityName) }
    LaunchedEffect(key) { titleCount = TmdbMetadataService.entityTitleCount(entityKind, entityId) }

    // Resolved here, not inside the page's lazy list.
    val name = header?.name?.takeIf { it.isNotBlank() } ?: entityName
    val kindLabel = stringResource(
        if (entityKind == TmdbEntityKind.NETWORK) Res.string.details_browse_kind_network else Res.string.details_browse_kind_company,
    )
    val countLabel = titleCount?.takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.entity_browse_title_count, it, it) }
    val facts = entityBrowseFacts(kindLabel, header, countLabel)
    val aboutLabel = stringResource(Res.string.entity_browse_about)
    val logoUrl = header?.logo
    val description = header?.description?.takeIf { it.isNotBlank() }

    TagBrandPage(
        selection = selection,
        session = session,
        name = name,
        testTag = "entity_browse_$key",
        fallbackBackdropUrl = null,
        isTopRoute = isTopRoute,
        onBack = onBack,
        onPosterClick = onOpenMeta,
        onPosterLongClick = onPosterLongClick,
        onCatalogClick = {},
        logo = { compact -> EntityLogo(logoUrl, name, compact) },
        modifier = modifier,
        // A network has shows only, so it gets no All / Movies / Shows.
        scopes = if (entityKind == TmdbEntityKind.NETWORK) listOf(SearchScope.All) else TagScopes,
        stateKey = key,
        bandDetails = { EntityBandDetails(name, facts, kindLabel, aboutLabel, description) },
    )
}

/**
 * The logo on Details' light chip, since TMDB draws these logos for a light page. Above the hero a
 * brand without a logo shows nothing here (its name stands beside it). In the pinned row, where the
 * name is not shown, the name stands in.
 */
@Composable
private fun EntityLogo(logoUrl: String?, name: String, compact: Boolean) {
    val state = rememberTrimmedLogo(logoUrl)
    val logo = (state as? TrimmedLogoState.Ready)?.logo
    if (compact) {
        Crossfade(logo, animationSpec = tween(200), label = "entity_logo_compact") { ready ->
            if (ready != null) {
                EntityLogoChip(ready.painter, ready.aspectRatio, name, height = 16.dp, maxWidth = 96.dp, compact = true)
            } else {
                Text(
                    name,
                    style = redesignText(18.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("entity_browse_pinned_name"),
                )
            }
        }
        return
    }
    // Slides the name aside as the logo arrives, so it never jumps.
    AnimatedVisibility(
        visible = logo != null,
        enter = fadeIn(tween(220)) + expandHorizontally(tween(320, easing = FastOutSlowInEasing), expandFrom = Alignment.Start),
        exit = fadeOut(tween(140)) + shrinkHorizontally(tween(320, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start),
    ) {
        var shown by remember { mutableStateOf(logo) }
        if (logo != null) shown = logo
        shown?.let {
            Box(Modifier.padding(end = 16.dp)) {
                EntityLogoChip(it.painter, it.aspectRatio, name, height = 24.dp, maxWidth = 140.dp, compact = false)
            }
        }
    }
}

@Composable
private fun EntityLogoChip(painter: Painter, aspectRatio: Float, name: String, height: Dp, maxWidth: Dp, compact: Boolean) {
    Box(
        Modifier.clip(RoundedCornerShape(if (compact) 8.dp else 12.dp)).background(ProductionChipBackground)
            .padding(horizontal = if (compact) 9.dp else 14.dp, vertical = if (compact) 6.dp else 10.dp)
            .testTag(if (compact) "entity_browse_pinned_logo" else "entity_browse_logo"),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painter,
            contentDescription = name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(height).width((height * aspectRatio).coerceAtMost(maxWidth)),
        )
    }
}

/** Beside the logo: the name over its facts, and About at the row's end when TMDB has a description. */
@Composable
private fun RowScope.EntityBandDetails(name: String, facts: String, kindLabel: String, aboutLabel: String, description: String?) {
    Column(Modifier.weight(1f)) {
        Text(
            name,
            style = redesignText(22.sp, FontWeight.Bold, letterSpacing = RedesignTightTracking, lineHeight = 26.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("entity_browse_name"),
        )
        Text(
            facts,
            style = redesignText(13.sp, color = RedesignColors.textSecondary, lineHeight = 18.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("entity_browse_facts"),
        )
    }
    AnimatedVisibility(description != null, enter = fadeIn(tween(220)), exit = fadeOut(tween(140))) {
        var shown by remember { mutableStateOf(description) }
        if (description != null) shown = description
        // The popover is a zero-size child: kept in a Box so it never takes part in the row.
        Box(Modifier.padding(start = 16.dp)) {
            val state = remember { MutableTransitionState(false) }
            var bounds by remember { mutableStateOf(Rect.Zero) }
            val dismiss = { state.targetState = false }
            RedesignPillButton(
                label = aboutLabel,
                onClick = { state.targetState = !state.targetState },
                modifier = Modifier.testTag("entity_browse_about").onGloballyPositioned { bounds = it.boundsInWindow() },
            )
            BoardAnchoredPopover(state, bounds, bounds, BoardPopoverPlacement.Below, dismiss) {
                BoardPopoverPanel(name, kindLabel, dismiss, 440.dp, "entity_browse_about_panel") {
                    Text(
                        shown.orEmpty(),
                        style = redesignText(13.5.sp, color = RedesignColors.textSecondary, lineHeight = 21.sp),
                        modifier = Modifier.heightIn(max = 360.dp).containedScroll().verticalScroll(rememberScrollState())
                            .padding(horizontal = 2.dp).testTag("entity_browse_about_text"),
                    )
                }
            }
        }
    }
}
