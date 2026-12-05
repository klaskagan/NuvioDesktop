package com.nuvio.app.features.tmdb

private const val TMDB_W1280_IMAGE_PREFIX = "https://image.tmdb.org/t/p/w1280/"
private const val TMDB_ORIGINAL_IMAGE_PREFIX = "https://image.tmdb.org/t/p/original/"

internal fun originalTmdbImageUrl(imageUrl: String?): String? {
    if (imageUrl == null || !imageUrl.startsWith(TMDB_W1280_IMAGE_PREFIX)) return imageUrl

    return TMDB_ORIGINAL_IMAGE_PREFIX + imageUrl.removePrefix(TMDB_W1280_IMAGE_PREFIX)
}

private val TMDB_SIZED_SVG = Regex("""^https://image\.tmdb\.org/t/p/(?!original/)[a-z0-9]+/[^/?#]+\.svg(?=$|[?#])""")

/**
 * TMDB keeps some title logos as SVG and serves a PNG copy of each at every size but `original`.
 * The app's image loader does not draw every such SVG (Illustrator exports with entity
 * declarations failed), so a screen showed the plain title where WebKit showed the logo.
 */
internal fun tmdbRasterImageUrl(imageUrl: String): String {
    val match = TMDB_SIZED_SVG.find(imageUrl) ?: return imageUrl
    return match.value.removeSuffix(".svg") + ".png" + imageUrl.substring(match.range.last + 1)
}

/** Links saved before [tmdbRasterImageUrl] was applied (watch progress, cached metadata) still name the SVG. */
internal class TmdbSvgLogoInterceptor : coil3.intercept.Interceptor {
    override suspend fun intercept(chain: coil3.intercept.Interceptor.Chain): coil3.request.ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed()
        val raster = tmdbRasterImageUrl(url)
        if (raster == url) return chain.proceed()
        return chain.withRequest(chain.request.newBuilder().data(raster).build()).proceed()
    }
}
