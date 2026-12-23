package com.nuvio.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.*
import com.nuvio.app.features.go3.Go3Browse
import com.nuvio.app.features.go3.Go3BrowseCatalog
import com.nuvio.app.features.go3.Go3BrowseSource
import com.nuvio.app.features.go3.Go3CatalogueQuery
import com.nuvio.app.features.go3.Go3GridTarget
import com.nuvio.app.features.go3.Go3PageSession
import com.nuvio.app.features.go3.Go3ServiceScreen
import com.nuvio.app.features.go3.Go3Tab
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Home design "Go3 · service page" and "Go3 · browse grid" drawn from Go3's real public catalogue
 * (no account: every listed title counts as in the plan). Network, so only with NUVIO_GO3_CAPTURE=1.
 * PNGs go to build/reports/go3-page for review.
 */
@OptIn(ExperimentalTestApi::class)
class Go3PageCaptureTest {
    private val output = File("build/reports/go3-page").apply { mkdirs() }
    private fun ComposeUiTest.save(name: String) {
        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(output, "$name.png"))
    }

    private class EverythingInPlan(private val public: Go3BrowseCatalog) : Go3BrowseSource by public {
        override val rememberedSignedIn: Boolean? get() = true
        override fun rememberSignedIn(signedIn: Boolean) = Unit
        override suspend fun owned(): Set<Long> =
            Go3Tab.entries.flatMap { it.pages }.distinct().flatMap { slug ->
                public.page(slug, "EN").let { page -> page.hero + page.sections.flatMap { it.titles } }
            }.map { it.id }.toSet()
    }

    /**
     * Lets images arrive, then lets their fades finish. Each frame of this page is costly to draw
     * (about 150 ms here), so real time passes with few frames.
     */
    private fun ComposeUiTest.settle(seconds: Int = 4) {
        repeat(seconds) {
            Thread.sleep(1_000)
            mainClock.advanceTimeBy(50)
        }
        mainClock.advanceTimeBy(600)
    }

    private fun ComposeUiTest.until(condition: () -> Boolean) {
        val end = System.currentTimeMillis() + 30_000
        while (!condition()) {
            check(System.currentTimeMillis() < end) { "timed out" }
            mainClock.advanceTimeBy(100)
            Thread.sleep(100)
        }
    }

    @Test
    fun go3PageAndGrid() {
        assumeTrue(System.getenv("NUVIO_GO3_CAPTURE") == "1")
        Go3Browse.reset()
        val realSearch = Go3Browse.search
        Go3Browse.search = { _, _ -> emptyList() }
        Go3Browse.source = EverythingInPlan(Go3BrowseCatalog(accountProducts = { emptySet() }, language = { "EN" }, store = null))
        // Go3's pages load first (runTest gives the test body one minute); the page then reads them from the cache.
        runBlocking {
            Go3Browse.tab(Go3Tab.All)
            Go3Browse.tab(Go3Tab.Movies)
            Go3Browse.catalogue(Go3CatalogueQuery(series = false))
            Go3Browse.tab(Go3Tab.Sport)
        }
        Go3PageSession.tab = Go3Tab.All
        Go3PageSession.grid = null
        Go3PageSession.contents.clear()
        try {
            capture()
        } finally {
            Go3PageSession.grid = null
            Go3PageSession.contents.clear()
            Go3Browse.reset()
            Go3Browse.source = null
            Go3Browse.search = realSearch
        }
    }

    private fun capture() = runDesktopComposeUiTest(width = 1360, height = 1300) {
        // The hero carousel never idles: the clock is driven by hand, as frames pass.
        mainClock.autoAdvance = false
        var shown by mutableStateOf(true)
        setContent {
            AppEnvironment {
                if (shown) Go3ServiceScreen(onBack = {}, onPosterClick = {}, onPosterLongClick = null)
            }
        }
        until { Go3PageSession.contents[Go3Tab.All] != null }
        settle()
        save("go3-all")

        Go3PageSession.tab = Go3Tab.Movies
        until { Go3PageSession.contents[Go3Tab.Movies] != null }
        settle()
        save("go3-movies")

        Go3PageSession.grid = Go3GridTarget(-2L, "All movies", Go3CatalogueQuery(series = false))
        until { onAllNodesWithTag("grid_menu_audio", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        settle()
        save("go3-grid")

        // Sport: Competitions and Sports as service-style cards.
        Go3PageSession.grid = null
        Go3PageSession.tab = Go3Tab.Sport
        until { Go3PageSession.contents[Go3Tab.Sport] != null }
        settle(8)
        save("go3-sport")
        // Leaving the page ends its endless work (the carousel), so the test can finish.
        shown = false
        mainClock.advanceTimeBy(1_000)
    }
}
