package com.nuvio.app.features.home.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import com.nuvio.app.core.ui.prepareArtworkBackdrop
import com.nuvio.app.core.ui.rememberArtworkBackdrop
import com.nuvio.app.features.catalog.CatalogTarget
import com.nuvio.app.features.catalog.resolveCollectionSource
import com.nuvio.app.features.collection.TmdbCollectionSourceResolver
import com.nuvio.app.features.home.HomeCatalogSection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/**
 * "Row styles · Collage banner" themed to its catalog: the scrim takes the picked backdrop's own
 * colour, and a studio or network row shows its logo in place of the name.
 */

/** The banner's scrim colour for a picked backdrop: its most colourful tone, kept dark. Null while loading. */
@Composable
internal fun rememberCollageTone(backdropUrl: String?): Color? {
    val bitmap = rememberArtworkBackdrop(backdropUrl)
    var tone by remember(backdropUrl) { mutableStateOf<Color?>(null) }
    LaunchedEffect(bitmap) {
        val image = bitmap ?: return@LaunchedEffect
        tone = withContext(Dispatchers.Default) { runCatching { collageTone(image) }.getOrNull() }
    }
    return tone
}

/**
 * The image's main colour: the hue that most of its colourful pixels share (Marvel's reds, Star
 * Wars' blues), averaged over those pixels. Averaging every pixel mixed red and blue into grey.
 * Darkened to luminance 0.025 with the hue kept, so white text keeps its contrast.
 */
internal fun collageTone(image: ImageBitmap): Color {
    val pixels = image.toPixelMap()
    val buckets = 12
    val weight = DoubleArray(buckets)
    val r = DoubleArray(buckets)
    val g = DoubleArray(buckets)
    val b = DoubleArray(buckets)
    for (y in 0 until image.height) for (x in 0 until image.width) {
        val c = pixels[x, y]
        val hi = max(c.red, max(c.green, c.blue))
        val lo = min(c.red, min(c.green, c.blue))
        val chroma = hi - lo
        if (hi <= 0.08f || chroma / hi < 0.3f) continue
        val hue = when (hi) {
            c.red -> ((c.green - c.blue) / chroma).let { if (it < 0) it + 6f else it }
            c.green -> (c.blue - c.red) / chroma + 2f
            else -> (c.red - c.green) / chroma + 4f
        } / 6f
        val i = (hue * buckets).toInt().coerceIn(0, buckets - 1)
        val w = (chroma * hi).toDouble()
        weight[i] += w
        r[i] += c.red * w
        g[i] += c.green * w
        b[i] += c.blue * w
    }
    val best = weight.indices.maxByOrNull { weight[it] } ?: return Color.Black
    if (weight[best] <= 0.0) return darkenedTo(Color(0.5f, 0.5f, 0.5f), 0.025f)
    val main = Color((r[best] / weight[best]).toFloat(), (g[best] / weight[best]).toFloat(), (b[best] / weight[best]).toFloat())
    return darkenedTo(main, 0.025f)
}

private fun darkenedTo(color: Color, cap: Float): Color {
    if (color.luminance() <= cap) return color
    var lo = 0f
    var hi = 1f
    repeat(16) {
        val mid = (lo + hi) / 2
        if (Color(color.red * mid, color.green * mid, color.blue * mid).luminance() > cap) hi = mid else lo = mid
    }
    return Color(color.red * lo, color.green * lo, color.blue * lo)
}

/** A row's brand logo and whether it must be drawn white (a dark wordmark on the dark banner). */
internal data class CollageLogo(val url: String, val whiten: Boolean)

private val collageLogos = mutableStateMapOf<CatalogTarget, CollageLogo>()
private val collageLogoMisses = mutableSetOf<CatalogTarget>()

/** The studio's or network's TMDB logo for a company / network row, else null (the name stays). */
@Composable
internal fun rememberCollageLogo(section: HomeCatalogSection): CollageLogo? = rememberBrandLogo(section.target)

/** The brand logo for any page or row reading [target] (the Collage banner and the See all page it opens). */
@Composable
internal fun rememberBrandLogo(target: CatalogTarget): CollageLogo? {
    // Go3's own logo (white GO, blue and yellow 3) in the name's place, as the Go3 frames draw it.
    if (target is CatalogTarget.Go3) return remember { CollageLogo(com.nuvio.app.features.go3.Go3Browse.LOGO_URL, whiten = false) }
    if (target !is CatalogTarget.CollectionSource) return null
    val context = LocalPlatformContext.current
    LaunchedEffect(target) {
        if (target in collageLogos || target in collageLogoMisses) return@LaunchedEffect
        val url = runCatching {
            resolveCollectionSource(target)?.let { TmdbCollectionSourceResolver.brandLogoUrl(it) }
        }.getOrNull()
        if (url == null) {
            collageLogoMisses += target
            return@LaunchedEffect
        }
        // A small copy, only to tell a dark wordmark (Lucasfilm) from a coloured badge (Marvel Studios).
        val request = ImageRequest.Builder(context).data(url).size(128).precision(Precision.INEXACT).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
        if (result == null) {
            collageLogoMisses += target
            return@LaunchedEffect
        }
        val whiten = withContext(Dispatchers.Default) {
            runCatching { opaqueLuminance(prepareArtworkBackdrop(result.image)) < DarkLogoLuminance }.getOrDefault(false)
        }
        collageLogos[target] = CollageLogo(url, whiten)
    }
    return collageLogos[target]
}

private const val DarkLogoLuminance = 0.22f

/** Mean luminance of a logo's visible pixels (alpha-weighted, so the transparent surround is ignored). */
internal fun opaqueLuminance(image: ImageBitmap): Float {
    val pixels = image.toPixelMap()
    var total = 0.0
    var weight = 0.0
    for (y in 0 until image.height) for (x in 0 until image.width) {
        val c = pixels[x, y]
        total += c.copy(alpha = 1f).luminance() * c.alpha
        weight += c.alpha
    }
    return if (weight <= 0.0) 1f else (total / weight).toFloat()
}
