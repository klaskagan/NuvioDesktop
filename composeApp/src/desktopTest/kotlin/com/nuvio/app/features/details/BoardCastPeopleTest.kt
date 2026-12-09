package com.nuvio.app.features.details

import com.nuvio.app.features.details.components.boardCastPeople
import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-91: the Cast & crew tab includes the director and writers an addon lists apart from the cast. */
class BoardCastPeopleTest {
    private val crew = setOf("Creator", "Director", "Writer")
    private fun meta(cast: List<MetaPerson>, director: List<String> = emptyList(), writer: List<String> = emptyList()) =
        MetaDetails(id = "tt1", type = "movie", name = "Film", cast = cast, director = director, writer = writer)

    @Test
    fun addsDirectorAndWritersAfterTheCast() {
        val people = boardCastPeople(meta(listOf(MetaPerson("Actor", "Role")), listOf("Dee Rector"), listOf("Ann Writer", "Actor")), "Director", "Writer", crew)
        assertEquals(listOf("Actor" to "Role", "Dee Rector" to "Director", "Ann Writer" to "Writer"), people.map { it.name to it.role })
    }

    @Test
    fun keepsTheCastWhenItAlreadyHasCrew() {
        val cast = listOf(MetaPerson("Actor", "Role"), MetaPerson("Dee Rector", "Director"))
        assertEquals(cast, boardCastPeople(meta(cast, listOf("Someone Else")), "Director", "Writer", crew))
    }
}
