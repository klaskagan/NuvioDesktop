package com.nuvio.app.features.addons

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import kotlin.test.Test

/**
 * Measures the desktop HTTP client on a Home-like load: bursts of parallel GETs across several
 * hosts, then a second and third burst after a pause, as when the user opens another page.
 * Opt-in (real network): `NUVIO_HTTP_BENCH=1 scripts/gradle-locked.sh :composeApp:desktopTest
 * --tests '*HttpClientBenchmarkTest'`. Results go to stdout and build/reports/http-benchmark.txt.
 */
class HttpClientBenchmarkTest {
    private val urls = listOf(
        "https://v3-cinemeta.strem.io/manifest.json",
        "https://v3-cinemeta.strem.io/catalog/movie/top.json",
        "https://v3-cinemeta.strem.io/catalog/series/top.json",
        "https://v3-cinemeta.strem.io/meta/movie/tt0111161.json",
        "https://opensubtitles-v3.strem.io/manifest.json",
        "https://torrentio.strem.fun/manifest.json",
        "https://api.themoviedb.org/3/configuration",
        "https://api.trakt.tv/movies/trending",
        "https://api.strem.io/api/addonCollectionGet",
        "https://watchhub.strem.io/manifest.json",
        "https://anime-kitsu.strem.fun/manifest.json",
        "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=Q42&format=json&props=labels&languages=en",
    )

    @Test
    fun homeLikeBursts() = runBlocking {
        assumeTrue("set NUVIO_HTTP_BENCH=1 to run", System.getenv("NUVIO_HTTP_BENCH") == "1")
        val report = StringBuilder()
        val rounds = listOf("cold", "warm after 3 s", "warm after 15 s")
        val pauses = listOf(0L, 3_000L, 15_000L)
        rounds.forEachIndexed { index, label ->
            delay(pauses[index])
            val timings = timedBurst()
            val sorted = timings.sorted()
            val line = "%-16s requests=%d median=%d ms p90=%d ms total=%d ms wall".format(
                label,
                sorted.size,
                sorted[sorted.size / 2],
                sorted[(sorted.size * 9) / 10],
                lastWallMs,
            )
            println("HTTP-BENCH $line")
            report.appendLine(line)
        }
        java.io.File("build/reports").mkdirs()
        java.io.File("build/reports/http-benchmark.txt").writeText(report.toString())
    }

    private var lastWallMs = 0L

    /** Three requests per URL at once, like a Home load where several rows share an addon. */
    private suspend fun timedBurst(): List<Long> = kotlinx.coroutines.coroutineScope {
        val start = System.nanoTime()
        val results = (urls + urls + urls).map { url ->
            async {
                val t0 = System.nanoTime()
                runCatching {
                    httpRequestRaw(method = "GET", url = url, headers = mapOf("Accept" to "application/json"), body = "")
                }
                (System.nanoTime() - t0) / 1_000_000
            }
        }.awaitAll()
        lastWallMs = (System.nanoTime() - start) / 1_000_000
        results
    }
}
