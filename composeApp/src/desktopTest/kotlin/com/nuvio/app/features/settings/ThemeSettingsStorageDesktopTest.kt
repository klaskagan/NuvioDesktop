package com.nuvio.app.features.settings

import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class ThemeSettingsStorageDesktopTest {
    @Test
    fun `device language resolves to captured system locale`() {
        val systemLocale = Locale.forLanguageTag("en-US")

        assertEquals(systemLocale, resolveDesktopAppLocale(AppLanguage.DEVICE.code, systemLocale))
    }

    @Test
    fun `explicit language resolves from its language tag`() {
        val systemLocale = Locale.forLanguageTag("en-US")

        assertEquals(
            Locale.forLanguageTag("pt-BR"),
            resolveDesktopAppLocale("pt-BR", systemLocale),
        )
    }

    @Test
    fun `lithuanian is a selectable app language`() {
        val systemLocale = Locale.forLanguageTag("en-US")

        assertEquals(AppLanguage.LITHUANIAN, AppLanguage.fromCode("lt"))
        val lithuanian = resolveDesktopAppLocale(AppLanguage.LITHUANIAN.code, systemLocale)
        assertEquals("lt", lithuanian.language)
        assertEquals("", lithuanian.country)
    }

    @Test
    fun `lithuanian and russian weeks start on monday on an american device`() {
        val systemLocale = Locale.forLanguageTag("en-US")

        for (code in listOf("lt", "ru")) {
            val locale = resolveDesktopAppLocale(code, systemLocale)
            assertEquals(DayOfWeek.MONDAY, WeekFields.of(locale).firstDayOfWeek, code)
            assertEquals(code, locale.stripExtensions().toLanguageTag())
        }
        // English follows the device's region: Sunday in the US, Monday in Lithuania.
        assertEquals(DayOfWeek.SUNDAY, WeekFields.of(resolveDesktopAppLocale("en", systemLocale)).firstDayOfWeek)
        assertEquals(DayOfWeek.MONDAY, WeekFields.of(resolveDesktopAppLocale("en", Locale.forLanguageTag("lt-LT"))).firstDayOfWeek)
    }
}
