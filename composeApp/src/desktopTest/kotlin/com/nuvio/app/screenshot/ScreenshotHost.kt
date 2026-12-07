package com.nuvio.app.screenshot

import org.junit.Assume

/**
 * Screenshot references are recorded and verified on Linux only (NUVIO-WORK-23): macOS draws
 * font anti-aliasing differently, so a Mac compare fails on every text edge.
 *
 * The Gradle tasks `recordRoborazziDesktop` / `verifyRoborazziDesktop` already skip on other
 * hosts. This guard covers a record or verify switched on some other way: the test is skipped,
 * never failed, on a host that cannot match the references.
 */
internal object ScreenshotHost {
    private val hostOs: String
        get() = System.getProperty("nuvio.screenshots.host") ?: System.getProperty("os.name").orEmpty()

    private val capturing: Boolean
        get() = listOf("roborazzi.test.record", "roborazzi.test.verify", "roborazzi.test.compare")
            .any { System.getProperty(it) == "true" }

    fun assumeReferencesMatchThisHost() {
        Assume.assumeTrue(
            "Screenshot references are Linux-only; skipped on $hostOs.",
            !capturing || hostOs.contains("linux", ignoreCase = true),
        )
    }
}
