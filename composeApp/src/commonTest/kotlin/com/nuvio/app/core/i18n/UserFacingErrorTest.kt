package com.nuvio.app.core.i18n

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class UserFacingErrorTest {
    @Test
    fun userFacingExceptionKeepsItsLocalizedMessage() {
        assertEquals("Не удалось загрузить каталог", UserFacingException("Не удалось загрузить каталог").userMessage())
    }

    @Test
    fun otherExceptionsNeverReachTheScreen() {
        // A server or library message is English log text: the caller shows its localized fallback.
        assertNull(IllegalStateException("HTTP 500 from api.example.com").userMessage())
        assertNull(RuntimeException("Connection reset").userMessage())
    }

    @Test
    fun userErrorThrowsAUserFacingException() {
        val error = assertFailsWith<UserFacingException> { userError("Brak wyników") }
        assertEquals("Brak wyników", error.userMessage())
    }

    @Test
    fun userArgumentErrorStaysAnIllegalArgumentExceptionAndReachesTheScreen() {
        // Callers such as AddonRepository.addAddon catch input checks as IllegalArgumentException.
        val error = assertFailsWith<IllegalArgumentException> { userArgumentError("Įveskite adresą") }
        assertEquals("Įveskite adresą", error.userMessage())
    }
}
