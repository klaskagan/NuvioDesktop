package com.nuvio.app.features.tmdb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TmdbImageUrlsTest {

    @Test
    fun `w1280 tmdb image uses original size`() {
        assertEquals(
            "https://image.tmdb.org/t/p/original/backdrop.jpg?language=en",
            originalTmdbImageUrl("https://image.tmdb.org/t/p/w1280/backdrop.jpg?language=en"),
        )
    }

    @Test
    fun `other tmdb sizes remain unchanged`() {
        val posterUrl = "https://image.tmdb.org/t/p/w500/poster.jpg"

        assertEquals(posterUrl, originalTmdbImageUrl(posterUrl))
    }

    @Test
    fun `non tmdb urls remain unchanged`() {
        val imageUrl = "https://example.com/t/p/w1280/backdrop.jpg"

        assertEquals(imageUrl, originalTmdbImageUrl(imageUrl))
    }

    @Test
    fun `null image url remains null`() {
        assertNull(originalTmdbImageUrl(null))
    }

    @Test
    fun `sized svg logo is requested as tmdb's png copy`() {
        // The Russian WandaVision logo: the app's opening showed the plain title because it could not draw the SVG.
        assertEquals(
            "https://image.tmdb.org/t/p/w500/rhvf8ybj3Ni3jITvbeUDfJSQHeY.png",
            tmdbRasterImageUrl("https://image.tmdb.org/t/p/w500/rhvf8ybj3Ni3jITvbeUDfJSQHeY.svg"),
        )
        assertEquals(
            "https://image.tmdb.org/t/p/w300/logo.png?language=ru",
            tmdbRasterImageUrl("https://image.tmdb.org/t/p/w300/logo.svg?language=ru"),
        )
        assertEquals("https://image.tmdb.org/t/p/w500/logo.png", buildImageUrl("/logo.svg", "w500"))
    }

    @Test
    fun `original svg, other formats and other hosts keep their url`() {
        // TMDB has no png copy at the original size.
        val original = "https://image.tmdb.org/t/p/original/logo.svg"
        val png = "https://image.tmdb.org/t/p/w500/logo.png"
        val other = "https://example.com/t/p/w500/logo.svg"

        assertEquals(original, tmdbRasterImageUrl(original))
        assertEquals(png, tmdbRasterImageUrl(png))
        assertEquals(other, tmdbRasterImageUrl(other))
    }
}
