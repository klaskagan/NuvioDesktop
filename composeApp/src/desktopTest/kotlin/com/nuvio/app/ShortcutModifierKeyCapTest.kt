package com.nuvio.app

import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-86: Linux and Windows show Ctrl where a Mac shows ⌘. */
class ShortcutModifierKeyCapTest {
    @Test
    fun keyCapFollowsTheOperatingSystem() {
        val mac = System.getProperty("os.name").orEmpty().lowercase().contains("mac")
        assertEquals(mac, isMacOs)
        assertEquals(if (mac) "⌘" else "Ctrl", shortcutModifierKeyCap)
    }
}
