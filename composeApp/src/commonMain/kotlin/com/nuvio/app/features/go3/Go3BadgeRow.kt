package com.nuvio.app.features.go3

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Adjust
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DownhillSkiing
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.IceSkating
import androidx.compose.material.icons.rounded.Pool
import androidx.compose.material.icons.rounded.Sledding
import androidx.compose.material.icons.rounded.SportsBasketball
import androidx.compose.material.icons.rounded.SportsFootball
import androidx.compose.material.icons.rounded.SportsHandball
import androidx.compose.material.icons.rounded.SportsHockey
import androidx.compose.material.icons.rounded.SportsKabaddi
import androidx.compose.material.icons.rounded.SportsMma
import androidx.compose.material.icons.rounded.SportsMotorsports
import androidx.compose.material.icons.rounded.SportsRugby
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Workspaces
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.NuvioCardDepthSurface
import com.nuvio.app.core.ui.NuvioShelfSection
import com.nuvio.app.core.ui.PosterLandscapeAspectRatio
import com.nuvio.app.core.ui.desktopCatalogShelfPosterBaseWidthDp
import com.nuvio.app.core.ui.landscapePosterWidth
import com.nuvio.app.core.ui.nuvioCardDepth
import com.nuvio.app.core.ui.posterCardClickable
import com.nuvio.app.core.ui.rememberPosterCardStyleUiState
import com.nuvio.app.features.home.MetaPreview
import com.nuvio.app.features.home.components.LocalHomeRowHeader

/**
 * Go3's competition and sport shortcuts, drawn as the streaming-service cards on My lists: a
 * landscape card in every row style. A competition fills its card with its badge's own colour
 * (Go3's badges are round images); a sport gets Nuvio's own card, an icon on its colour.
 */
@Composable
internal fun Go3BadgeRow(
    title: String,
    items: List<MetaPreview>,
    sectionPadding: Dp,
    onClick: (MetaPreview) -> Unit,
    modifier: Modifier = Modifier,
    /** Go3's sports (Nuvio draws their cards); false for competitions, which use Go3's badges. */
    sports: Boolean = false,
) {
    val rowHeader = LocalHomeRowHeader.current
    val posterCardStyle = rememberPosterCardStyleUiState()
    val cardWidth = landscapePosterWidth(desktopCatalogShelfPosterBaseWidthDp(posterCardStyle.widthDp))
    val shape = RoundedCornerShape(posterCardStyle.cornerRadiusDp.dp)
    NuvioShelfSection(
        title = title,
        entries = items,
        modifier = modifier,
        headerHorizontalPadding = sectionPadding,
        rowContentPadding = PaddingValues(horizontal = sectionPadding),
        eyebrow = "Go3",
        key = { it.id },
        headerModifier = rowHeader?.modifier ?: Modifier,
        rowOverlay = rowHeader?.rowOverlay,
        headerLeading = rowHeader?.leading,
        headerActions = rowHeader?.actions,
        showViewAll = false,
    ) { item ->
        val sport = if (sports) Go3Browse.categoryId(item)?.let(::sportArt) ?: OtherSport else null
        Box(
            Modifier.width(cardWidth).aspectRatio(PosterLandscapeAspectRatio)
                .clip(shape)
                .nuvioCardDepth(shape = shape, surface = NuvioCardDepthSurface.Posters)
                .posterCardClickable(onClick = { onClick(item) }, onLongClick = null, hoverScaleEnabled = false),
            contentAlignment = Alignment.Center,
        ) {
            if (sport != null) SportCard(item.name, sport) else CompetitionCard(item)
        }
    }
}

@Composable
private fun CompetitionCard(item: MetaPreview) {
    var fill by remember(item.poster) { mutableStateOf<Color?>(null) }
    var failed by remember(item.poster) { mutableStateOf(false) }
    val background by animateColorAsState(fill ?: MaterialTheme.colorScheme.surface, tween(260), label = "go3_badge_fill")
    val shown by animateFloatAsState(if (fill != null) 1f else 0f, tween(260), label = "go3_badge_alpha")
    Box(Modifier.fillMaxSize().background(background), contentAlignment = Alignment.Center) {
        if (item.poster != null && !failed) {
            // The round badge a little larger than the card, so its edge falls on the matching fill.
            NuvioAsyncImage(
                model = item.poster,
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                onSuccess = { fill = badgeFill(it.painter) ?: Color(0xFF1B1B1F) },
                onError = { failed = true },
                // Go3's badges are shaded circles: the edge fades into the card so no ring shows.
                modifier = Modifier.fillMaxHeight().aspectRatio(1f)
                    .graphicsLayer {
                        scaleX = BADGE_SCALE
                        scaleY = BADGE_SCALE
                        alpha = shown
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(BadgeEdgeFade, blendMode = BlendMode.DstIn)
                    },
            )
        }
        if (item.poster == null || failed) {
            Text(
                item.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = Color.White.copy(alpha = 0.86f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }
}

@Composable
private fun SportCard(name: String, art: SportArt) {
    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(art.from, art.to), start = Offset.Zero, end = Offset.Infinite)),
    ) {
        // A large, faint copy of the icon bleeding off the right edge, and the crisp one beside the name.
        Icon(
            art.icon,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.14f),
            modifier = Modifier.align(Alignment.CenterEnd).size(132.dp).offset(x = 30.dp),
        )
        Icon(
            art.icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(14.dp).size(34.dp),
        )
        Text(
            name,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 17.sp),
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
        )
    }
}

private const val BADGE_SCALE = 1.16f

/** Opaque to 72% of the badge's radius, clear at 96%: past the logo, before the round edge. */
private val BadgeEdgeFade = Brush.radialGradient(0.72f to Color.Black, 0.96f to Color.Transparent)

/** The colour just inside the badge's round edge, averaged at its four sides; null when transparent. */
private fun badgeFill(painter: Painter): Color? = runCatching {
    val side = 48
    val bitmap = ImageBitmap(side, side)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(side.toFloat(), side.toFloat())) {
        with(painter) { draw(size) }
    }
    val pixels = IntArray(side * side)
    bitmap.readPixels(pixels)
    val inset = 4
    val points = listOf(side / 2 to inset, side / 2 to side - 1 - inset, inset to side / 2, side - 1 - inset to side / 2)
    val samples = points.map { (x, y) -> pixels[y * side + x] }.filter { (it ushr 24) > 200 }
    if (samples.isEmpty()) return@runCatching null
    fun channel(shift: Int) = samples.sumOf { (it shr shift) and 0xFF } / samples.size
    Color(red = channel(16), green = channel(8), blue = channel(0))
}.getOrNull()

private val OtherSport = SportArt(Icons.Rounded.EmojiEvents, Color(0xFF607D8B), Color(0xFF263238))

internal data class SportArt(val icon: ImageVector, val from: Color, val to: Color)

/** Nuvio's own card for each of Go3's sports, by Go3's category id; null for one Nuvio doesn't know. */
internal fun sportArt(categoryId: Long): SportArt? = when (categoryId) {
    4699682L -> SportArt(Icons.Rounded.SportsSoccer, Color(0xFF0F9D58), Color(0xFF0B4D2C))
    4699651L -> SportArt(Icons.Rounded.SportsBasketball, Color(0xFFF57C00), Color(0xFF8A3200))
    11802377L -> SportArt(Icons.Rounded.SportsMotorsports, Color(0xFFE53935), Color(0xFF6D0F12))
    4699679L -> SportArt(Icons.Rounded.SportsHockey, Color(0xFF29B6F6), Color(0xFF0D3C7A))
    4699650L -> SportArt(Icons.Rounded.SportsKabaddi, Color(0xFFD81B60), Color(0xFF5A0B2B))
    4699680L -> SportArt(Icons.Rounded.SportsMma, Color(0xFFC62828), Color(0xFF3E0A0A))
    4748829L -> SportArt(Icons.Rounded.SportsHandball, Color(0xFF7E57C2), Color(0xFF311B72))
    8609965L -> SportArt(Icons.Rounded.Pool, Color(0xFF00ACC1), Color(0xFF004D61))
    4748489L, 7108873L -> SportArt(Icons.Rounded.Workspaces, Color(0xFF2E7D32), Color(0xFF0E3B14))
    4802278L, 4982729L -> SportArt(Icons.Rounded.DownhillSkiing, Color(0xFF5C9DD6), Color(0xFF1F3F66))
    4797713L -> SportArt(Icons.Rounded.IceSkating, Color(0xFF80DEEA), Color(0xFF2E6C8E))
    4937277L, 4937825L, 6705654L -> SportArt(Icons.Rounded.Sledding, Color(0xFF90A4AE), Color(0xFF2F3E46))
    8601792L -> SportArt(Icons.Rounded.DirectionsRun, Color(0xFFFFB300), Color(0xFFB34700))
    11802391L -> SportArt(Icons.Rounded.Adjust, Color(0xFFEF5350), Color(0xFF1B5E20))
    11802386L -> SportArt(Icons.Rounded.SportsFootball, Color(0xFF8D6E63), Color(0xFF3E2723))
    6078457L -> SportArt(Icons.Rounded.SportsRugby, Color(0xFF43A047), Color(0xFF1A3D1C))
    else -> null
}
