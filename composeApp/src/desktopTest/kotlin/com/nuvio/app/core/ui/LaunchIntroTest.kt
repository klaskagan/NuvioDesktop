package com.nuvio.app.core.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LaunchIntroTest {
    @Test
    fun bundledIntroDecodesUpToTheFullLogo() {
        val bytes = assertNotNull(readLaunchIntroBytes(), "intro resource is bundled")
        val clip = readLaunchIntroClip(bytes)
        assertEquals(1280, clip.width)
        assertEquals(720, clip.height)
        assertTrue(clip.frameDurationsMs.size >= 150, "plays at full frame rate (identical frames are merged), got ${clip.frameDurationsMs.size} frames")
        // Frames 0 to 211 of the 60 fps clip: it stops on the full logo, before the clip fades to black.
        assertTrue(clip.durationMs in 3_400L..3_800L, "ends on the full logo at 3.5 s, got ${clip.durationMs} ms")
    }
}
