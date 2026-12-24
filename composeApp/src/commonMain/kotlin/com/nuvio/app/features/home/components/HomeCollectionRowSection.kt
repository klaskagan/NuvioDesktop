package com.nuvio.app.features.home.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import com.nuvio.app.features.home.HomeRowStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioCardDepthSurface
import com.nuvio.app.core.ui.LocalScreenActive
import com.nuvio.app.core.ui.NuvioShelfSection
import com.nuvio.app.core.ui.PosterLandscapeAspectRatio
import com.nuvio.app.core.ui.PosterZoomAnchor
import com.nuvio.app.core.ui.PosterZoomAnchorHolder
import com.nuvio.app.core.ui.PosterZoomOverlayCoordinator
import com.nuvio.app.core.ui.desktopCatalogShelfPosterBaseWidthDp
import com.nuvio.app.core.ui.landscapePosterWidth
import com.nuvio.app.core.ui.nuvioCardDepth
import com.nuvio.app.core.ui.nuvioFocusBorder
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.features.collection.Collection
import com.nuvio.app.features.collection.CollectionFolder
import com.nuvio.app.features.collection.usesConfiguredArtwork
import com.nuvio.app.features.details.components.BoardMenuAction
import com.nuvio.app.features.home.PosterShape
import com.nuvio.app.features.home.HomeCatalogSettingsRepository
import com.nuvio.app.features.home.collectionRowStyleSupplies
import com.nuvio.app.features.home.supportsHomeRowStyle
import com.nuvio.app.isDesktop
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.home_tile_hide_row
import nuvio.composeapp.generated.resources.home_tile_open
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomeCollectionRowSection(
    collection: Collection,
    modifier: Modifier = Modifier,
    sectionPadding: Dp? = null,
    animateGifs: Boolean = true,
    onFolderClick: ((collectionId: String, folderId: String) -> Unit)? = null,
    rowStyleKey: String? = null,
    rowStyle: HomeRowStyle = HomeRowStyle.Automatic,
) {
    if (collection.folders.isEmpty()) return

    // Held above the layouts: picking a style swaps the layout under the open menu or picker.
    var menuTile by remember(rowStyleKey) { mutableStateOf<CollectionTileTarget?>(null) }
    HomeCollectionRow(
        collection, modifier, sectionPadding, animateGifs, onFolderClick, rowStyleKey, rowStyle,
        onTileLongClick = if (rowStyleKey != null) ({ menuTile = it }) else null,
    )
    val tile = menuTile ?: return
    if (isDesktop) {
        CollectionTileMenu(
            tile = tile,
            collection = collection,
            rowStyleKey = rowStyleKey?.takeIf(::supportsHomeRowStyle),
            onOpen = onFolderClick?.let { open -> { open(collection.id, tile.folder.id) } },
            onHide = LocalHomeRowHeader.current?.onHide,
            onDismiss = {
                menuTile = null
                PosterZoomOverlayCoordinator.hide()
            },
        )
    } else if (rowStyleKey != null) {
        HomeRowStylePicker(rowStyleKey, onDismiss = { menuTile = null }, anchor = tile.cover?.bounds, title = collection.title)
    }
}

/** The tile whose menu is open: its lifted card, and its cover when a title sits under it. */
private class CollectionTileTarget(
    val folder: CollectionFolder,
    val anchor: PosterZoomAnchor?,
    val cover: HomeCardMenuRing? = null,
)

/** Home design "Collection tile · menu": Open, Row style with the current style, Hide this row. */
@Composable
private fun CollectionTileMenu(
    tile: CollectionTileTarget,
    collection: Collection,
    rowStyleKey: String?,
    onOpen: (() -> Unit)?,
    onHide: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    // Community collections can have a Hangul filler for a title, which draws as nothing.
    val rowTitle = collection.title.replace("\u3164", "").trim().takeIf { it.isNotEmpty() }
    HomeCardContextMenu(
        title = listOfNotNull(tile.folder.title, rowTitle).joinToString(" · "),
        anchor = tile.anchor,
        actions = listOfNotNull(
            onOpen?.let {
                BoardMenuAction(
                    stringResource(Res.string.home_tile_open, tile.folder.title),
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    "tile_menu_open",
                    onClick = it,
                )
            },
            rowStyleKey?.let { homeCardMenuRowStyleAction() },
            onHide?.let {
                BoardMenuAction(
                    stringResource(Res.string.home_tile_hide_row),
                    Icons.Rounded.VisibilityOff,
                    "tile_menu_hide",
                    separatorBefore = rowStyleKey == null && onOpen != null,
                    onClick = it,
                )
            },
        ),
        onDismiss = onDismiss,
        ring = tile.cover,
        rowStyleKey = rowStyleKey,
        rowStyleTitle = rowTitle,
    )
}

@Composable
private fun HomeCollectionRow(
    collection: Collection,
    modifier: Modifier,
    sectionPadding: Dp?,
    animateGifs: Boolean,
    onFolderClick: ((collectionId: String, folderId: String) -> Unit)?,
    rowStyleKey: String?,
    rowStyle: HomeRowStyle,
    onTileLongClick: ((CollectionTileTarget) -> Unit)?,
) {
    if (rowStyleKey != null) {
        val supplies = remember(collection.folders) { collectionRowStyleSupplies(collection.folders) }
        PublishRowSupplies(rowStyleKey, supplies)
    }
    // Compact list, Mosaic, Logo wall and Editorial band have their own layouts (desktop only).
    val styled = rowStyleKey != null && rowStyle.hasOwnLayout
    if (styled && !isDesktop) {
        HomeCollectionRow(collection, modifier, sectionPadding, animateGifs, onFolderClick, rowStyleKey, rowStyle.plainFallback, onTileLongClick)
        return
    }
    if (styled) {
        val settings by HomeCatalogSettingsRepository.uiState.collectAsStateWithLifecycle()
        val description = rowDescription(rowStyleKey, settings.rowDescriptions[rowStyleKey])
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            HomeStyledCollectionRow(
                title = collection.title,
                folders = collection.folders,
                rowStyle = rowStyle,
                description = description,
                sectionPadding = sectionPadding ?: homeSectionHorizontalPaddingForWidth(maxWidth.value),
                keyOf = { folder -> "collection_${collection.id}_folder_${folder.id}" },
                onFolderClick = onFolderClick?.let { open -> { folder -> open(collection.id, folder.id) } },
                onFolderLongClick = onTileLongClick?.let { open -> { folder -> open(CollectionTileTarget(folder, PosterZoomAnchorHolder.consume())) } },
            )
        }
        return
    }

    if (sectionPadding != null && rowStyleKey == null && rowStyle == HomeRowStyle.Automatic) {
        HomeCollectionRowSectionContent(
            collection = collection,
            modifier = modifier.fillMaxWidth(),
            sectionPadding = sectionPadding,
            animateGifs = animateGifs,
            onFolderClick = onFolderClick,
            onTileLongClick = onTileLongClick,
        )
    } else {
        BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
            HomeCollectionRowSectionContent(
                collection = collection,
                modifier = Modifier.fillMaxWidth(),
                sectionPadding = sectionPadding ?: homeSectionHorizontalPaddingForWidth(maxWidth.value),
                animateGifs = animateGifs,
                onFolderClick = onFolderClick,
                onTileLongClick = onTileLongClick,
                rowStyle = rowStyle,
                rankingLayout = if (rowStyle.isRankingSize) NumberedRankingLayout(maxWidth, rowStyle.rankingScale) else null,
            )
        }
    }
}

@Composable
private fun HomeCollectionRowSectionContent(
    collection: Collection,
    modifier: Modifier,
    sectionPadding: Dp,
    animateGifs: Boolean,
    onFolderClick: ((collectionId: String, folderId: String) -> Unit)?,
    onTileLongClick: ((CollectionTileTarget) -> Unit)?,
    rowStyle: HomeRowStyle = HomeRowStyle.Automatic,
    rankingLayout: NumberedRankingLayout? = null,
) {
    val shelfInset = rankingLayout?.inset ?: sectionPadding
    val rowHeader = LocalHomeRowHeader.current
    NuvioShelfSection(
        title = collection.title,
        entries = collection.folders,
        modifier = modifier,
        headerHorizontalPadding = shelfInset,
        rowContentPadding = PaddingValues(horizontal = shelfInset),
        itemSpacing = rankingLayout?.gap ?: 10.dp,
        key = { folder -> "collection_${collection.id}_folder_${folder.id}" },
        headerModifier = rowHeader?.modifier ?: Modifier,
        rowOverlay = rowHeader?.rowOverlay,
        headerLeading = rowHeader?.leading,
        headerActions = rowHeader?.actions,
        showViewAll = rowHeader?.showViewAll ?: true,
    ) { folder ->
        CollectionFolderCard(
            folder = folder,
            shape = rowStyle.posterShape ?: if (collection.usesConfiguredArtwork()) PosterShape.Landscape else folder.posterShape,
            rowStyle = rowStyle,
            rankingLayout = rankingLayout,
            onLongClick = onTileLongClick?.let { open ->
                { cover -> open(CollectionTileTarget(folder, PosterZoomAnchorHolder.consume(), cover)) }
            },
            animateGifs = animateGifs,
            onClick = onFolderClick?.let { { it(collection.id, folder.id) } },
        )
    }
}

@Composable
private fun CollectionFolderCard(
    folder: CollectionFolder,
    shape: PosterShape,
    rowStyle: HomeRowStyle,
    modifier: Modifier = Modifier,
    animateGifs: Boolean = true,
    onClick: (() -> Unit)? = null,
    /** Gets the cover alone, so the menu's ring leaves out the title under it. */
    onLongClick: ((cover: HomeCardMenuRing?) -> Unit)? = null,
    rankingLayout: NumberedRankingLayout? = null,
) {
    val posterCardStyle = rememberPosterCardStyleUiState()
    val basePosterWidthDp = desktopCatalogShelfPosterBaseWidthDp(posterCardStyle.widthDp)
    val cardWidth: Dp
    val aspectRatio: Float

    when (shape) {
        PosterShape.Poster -> {
            cardWidth = basePosterWidthDp.dp
            aspectRatio = 0.675f
        }
        PosterShape.Landscape -> {
            cardWidth = landscapePosterWidth((basePosterWidthDp * rowStyle.landscapeWidthFactor).roundToInt())
            aspectRatio = PosterLandscapeAspectRatio
        }
        PosterShape.Square -> {
            cardWidth = basePosterWidthDp.dp
            aspectRatio = 1f
        }
    }

    // Read on right-click or press-and-hold, so the ring sits on the cover where it is then.
    val coverCoordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val coverCorner = rankingLayout?.posterCorner ?: posterCardStyle.cornerRadiusDp.dp
    val density = LocalDensity.current
    val openMenu = onLongClick?.let { open ->
        {
            val bounds = coverCoordinates[0]?.takeIf { it.isAttached }?.boundsInRoot()
            open(
                bounds?.let {
                    val corner = if (rowStyle == HomeRowStyle.Round) with(density) { (it.minDimension / 2f).toDp() } else coverCorner
                    HomeCardMenuRing(it, corner)
                },
            )
        }
    }

    val shapeCorner = RoundedCornerShape(posterCardStyle.cornerRadiusDp.dp)
    Column(
        modifier = Modifier
            .nuvioFocusBorder(shapeCorner)
            .posterCardClickable(onClick = onClick, onLongClick = openMenu)
            .then(modifier)
            .width(rankingLayout?.posterWidth ?: cardWidth),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val coverShape = if (rowStyle == HomeRowStyle.Round) {
            CircleShape
        } else {
            RoundedCornerShape(coverCorner)
        }
        val imageUrl = collectionFolderCardImageUrl(folder)
        Card(
            modifier = Modifier
                .onGloballyPositioned { coverCoordinates[0] = it }
                .fillMaxWidth()
                .aspectRatio(if (rankingLayout == null) aspectRatio else 212f / 322f)
                .nuvioCardDepth(
                    shape = coverShape,
                    surface = NuvioCardDepthSurface.Posters,
                ),
            shape = coverShape,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            elevation = CardDefaults.cardElevation(
                defaultElevation = 2.dp,
            ),
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    !imageUrl.isNullOrBlank() -> {
                        CollectionCardRemoteImage(
                            imageUrl = imageUrl,
                            staticImageUrl = firstNonBlank(folder.coverImageUrl),
                            contentDescription = folder.title,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            animateIfPossible = animateGifs &&
                                isAnimatedCollectionFolderImage(folder, imageUrl) &&
                                LocalScreenActive.current,
                        )
                    }
                    !folder.coverEmoji.isNullOrBlank() -> {
                        Text(
                            text = folder.coverEmoji,
                            fontSize = 36.sp,
                        )
                    }
                    else -> {
                        Text(
                            text = folder.title.take(2).uppercase(),
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                if (!folder.hideTitle && rowStyle == HomeRowStyle.BannerWithTitle) {
                    Text(
                        text = folder.title,
                        modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (!folder.hideTitle && rowStyle != HomeRowStyle.BannerWithTitle) {
            Text(
                text = folder.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun collectionFolderCardImageUrl(folder: CollectionFolder): String? {
    return if (folder.mobileFocusGifEnabled) {
        firstNonBlank(folder.focusGifUrl, folder.coverImageUrl)
    } else {
        firstNonBlank(folder.coverImageUrl)
    }
}

private fun firstNonBlank(vararg candidates: String?): String? {
    return candidates.firstOrNull { !it.isNullOrBlank() }?.trim()
}

private fun isAnimatedCollectionFolderImage(
    folder: CollectionFolder,
    imageUrl: String,
): Boolean {
    val gifUrl = firstNonBlank(folder.focusGifUrl) ?: return false
    return folder.mobileFocusGifEnabled && imageUrl == gifUrl
}
