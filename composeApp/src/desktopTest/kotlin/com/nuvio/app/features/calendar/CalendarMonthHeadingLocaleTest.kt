package com.nuvio.app.features.calendar

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * NUVIO-BUG-120: Lithuanian (and Russian) month names are lower case, so Calendar's heading read
 * "gruodis 2026". Headings use the standalone form capitalised; dates inside a phrase keep the
 * platform's lower-case genitive ("14 gruodžio", "14 декабря").
 */
class CalendarMonthHeadingLocaleTest {
    private fun inLocale(tag: String, block: () -> Unit) {
        val original = Locale.getDefault()
        Locale.setDefault(Locale.forLanguageTag(tag))
        try {
            block()
        } finally {
            Locale.setDefault(original)
        }
    }

    @Test
    fun lithuanianHeadingsAreCapitalisedStandaloneMonths() = inLocale("lt") {
        assertEquals("Gruodis 2026", CalendarPlatform.monthLabel("2026-12-14"))
        assertEquals("Gruodis", CalendarPlatform.monthNameLabel("2026-12-14"))
        assertEquals("Sausis", CalendarPlatform.monthNameLabel("2027-01-03"))
        // Mid-sentence dates keep the lower-case genitive.
        assertEquals(true, CalendarPlatform.dateLabel("2026-12-14", "d MMMM").contains("gruodžio"))
    }

    @Test
    fun russianHeadingsAreCapitalisedStandaloneMonths() = inLocale("ru") {
        assertEquals("Декабрь 2026", CalendarPlatform.monthLabel("2026-12-14"))
        assertEquals("Декабрь", CalendarPlatform.monthNameLabel("2026-12-14"))
        assertEquals("Май", CalendarPlatform.monthNameLabel("2027-05-01"))
        assertEquals("14 декабря", CalendarPlatform.dateLabel("2026-12-14", "d MMMM"))
    }

    @Test
    fun englishHeadingsAreUnchanged() = inLocale("en") {
        assertEquals("December 2026", CalendarPlatform.monthLabel("2026-12-14"))
        assertEquals("December", CalendarPlatform.monthNameLabel("2026-12-14"))
    }
}
