package com.nuvio.app.features.details

import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-92: several unnamed trailers are numbered so the cards can be told apart. */
class NumberUnnamedTrailersTest {
    private fun trailer(key: String, name: String = "Trailer", displayName: String? = null) =
        MetaTrailer(id = key, key = key, name = name, site = "YouTube", displayName = displayName)

    @Test
    fun numbersOnlyTheUnnamedOnes() {
        val result = numberUnnamedTrailers(
            listOf(trailer("a"), trailer("b", name = "Teaser"), trailer("c"), trailer("d", displayName = "Final")),
            "Trailer",
        )
        assertEquals(listOf("Trailer 1", "Teaser", "Trailer 2", "Trailer"), result.map { it.name })
    }

    @Test
    fun aSingleUnnamedTrailerKeepsThePlainName() {
        assertEquals(listOf("Trailer", "Teaser"), numberUnnamedTrailers(listOf(trailer("a"), trailer("b", name = "Teaser")), "Trailer").map { it.name })
    }
}
