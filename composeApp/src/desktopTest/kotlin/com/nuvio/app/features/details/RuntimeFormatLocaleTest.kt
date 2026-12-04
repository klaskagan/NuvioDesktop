package com.nuvio.app.features.details

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Upstream's Russian details_runtime_* strings are English ("1h 50m"), so the runtime uses the
 * fork's runtime_* keys. An addon's raw "1h 50m" is parsed and shown in the app language.
 */
class RuntimeFormatLocaleTest {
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
    fun runtimeFollowsTheAppLanguage() {
        inLocale("en") { assertEquals("1h 50m", formatRuntimeForDisplay("1h 50m")) }
        inLocale("ru") {
            assertEquals("1 ч 50 мин", formatRuntimeForDisplay("1h 50m"))
            assertEquals("2 ч", formatRuntimeFromMinutes(120))
            assertEquals("45 мин", formatRuntimeForDisplay("45"))
        }
        inLocale("lt") { assertEquals("1 val. 50 min.", formatRuntimeForDisplay("110m")) }
    }
}
