package com.nuvio.app.features.go3

import com.nuvio.app.features.settings.AppLanguage
import kotlin.test.Test
import kotlin.test.assertEquals

class Go3LanguageTest {
    @Test
    fun followsNuviosLanguageWhereGo3HasIt() {
        assertEquals("RU", Go3Language.of(AppLanguage.RUSSIAN, "lt"))
        assertEquals("LT", Go3Language.of(AppLanguage.LITHUANIAN, "en"))
        assertEquals("EN", Go3Language.of(AppLanguage.ENGLISH, "lt"))
        assertEquals("EN", Go3Language.of(AppLanguage.GERMAN, "lt"))
    }

    @Test
    fun deviceLanguageUsesTheComputersLanguage() {
        assertEquals("LT", Go3Language.of(AppLanguage.DEVICE, "lt"))
        assertEquals("RU", Go3Language.of(AppLanguage.DEVICE, "ru_RU"))
        assertEquals("EN", Go3Language.of(AppLanguage.DEVICE, "lv"))
        assertEquals("EN", Go3Language.of(AppLanguage.DEVICE, null))
    }
}
