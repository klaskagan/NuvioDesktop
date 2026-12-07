package com.nuvio.app.testing

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import org.junit.Assume.assumeTrue

/**
 * Full-app UI tests run on runTest's per-JVM default limit (runDesktopComposeUiTest ignores its own
 * testTimeout). desktop-ui-tests.init.gradle raises it above kotlinx-coroutines-test's 1 minute, and
 * keeps it under the class watchdog, which catches real hangs (NUVIO-BUG-56).
 */
class RunTestTimeoutTest {
    @Test
    fun runTestDefaultLimitIsRaisedButStaysUnderTheClassWatchdog() {
        assumeTrue(System.getProperty("nuvio.test.isolatedHome") == "true")
        val raw = assertNotNull(System.getProperty("kotlinx.coroutines.test.default_timeout"))
        val limit = Duration.parse(raw)
        assertTrue(limit > 1.minutes, "runTest limit $limit must exceed the 1-minute default")
        val classWatchdog = System.getProperty("nuvio.test.classTimeoutMin")?.toLongOrNull() ?: 0L
        if (classWatchdog > 0) {
            assertTrue(limit < classWatchdog.minutes, "runTest limit $limit must stay under the $classWatchdog-minute class watchdog")
        }
    }
}
