package com.nuvio.app.features.plugins

import com.nuvio.app.features.plugins.runtime.PluginRuntime
import com.nuvio.app.features.plugins.runtime.crypto.CryptoBridge
import com.nuvio.app.features.plugins.runtime.js.JsRuntime
import com.nuvio.app.features.addons.desktopHttpRequestRaw
import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.plugins.runtime.dom.boundedSelector
import com.nuvio.app.features.plugins.runtime.network.FetchBridge
import com.nuvio.app.features.plugins.runtime.network.PluginPublicOnlyDns
import com.nuvio.app.features.plugins.runtime.network.pluginHttpClient
import com.nuvio.app.features.plugins.runtime.network.isPublicPluginFetchAddress
import com.nuvio.app.features.plugins.runtime.network.parseNumericIpv4Host
import com.nuvio.app.features.plugins.runtime.network.pluginFetchTargetIsPublic
import com.nuvio.app.features.plugins.runtime.pluginDispatcher
import com.nuvio.app.features.plugins.runtime.withPluginTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import com.nuvio.app.features.tmdb.TmdbConfig
import com.nuvio.app.features.tmdb.TmdbSettingsRepository
import com.fleeksoft.ksoup.Ksoup
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import okhttp3.Dns
import kotlinx.coroutines.runBlocking
import java.net.InetSocketAddress
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * NUVIO-BUG-149: limits on what plugin code can reach and use. A plugin must not read loopback or
 * private-network services, must get the app's built-in TMDB key rather than the user's own, must
 * stay inside a memory limit, and its synchronous host calls (PBKDF2, random bytes, regex
 * selectors) must stay bounded so a stream search cannot pin a core.
 */
class PluginRuntimeLimitsDesktopTest {
    @BeforeTest
    fun resumeSearch() {
        PluginRuntime.setSearchPaused(false)
    }

    /**
     * Runs the plugin on its own thread and fails after [limitMs] instead of hanging the run: a
     * stuck host call ignores coroutine timeouts.
     */
    private fun runPlugin(code: String, limitMs: Long = 20_000): List<String> {
        val result = AtomicReference<Result<List<String>>?>(null)
        val worker = Thread({
            result.set(runCatching {
                runBlocking {
                    PluginRuntime.executePlugin(
                        code = code,
                        tmdbId = "1",
                        mediaType = "movie",
                        season = null,
                        episode = null,
                        scraperId = "plugin-limits-test",
                    ).map { it.title }
                }
            })
        }, "plugin-limits-test")
        worker.isDaemon = true
        worker.start()
        worker.join(limitMs)
        val outcome = result.get() ?: fail("the plugin call did not return within ${limitMs} ms")
        return outcome.getOrThrow()
    }

    private fun localServer(hits: AtomicInteger): HttpServer =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/private") { exchange ->
                hits.incrementAndGet()
                val body = "loopback-only-data".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            start()
        }

    @Test
    fun `fetch refuses loopback targets in every host form`() {
        val hits = AtomicInteger()
        val server = localServer(hits)
        try {
            val port = server.address.port
            val hosts = listOf("127.0.0.1", "127.1", "2130706433", "localhost", "[::1]", "[::ffff:127.0.0.1]", "0.0.0.0")
            val titles = runPlugin(
                """
                    module.exports.getStreams = async function() {
                        var hosts = ${hosts.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }};
                        var out = [];
                        for (var i = 0; i < hosts.length; i++) {
                            var r = await fetch("http://" + hosts[i] + ":$port/private");
                            var t = await r.text();
                            out.push({ title: hosts[i] + "|" + r.status + "|" + r.statusText + "|" + t, url: "https://example.test/" + i + ".mp4" });
                        }
                        return out;
                    };
                """.trimIndent(),
            )
            assertEquals(hosts.size, titles.size, "titles: $titles")
            titles.forEach { title ->
                assertTrue(!title.contains("loopback-only-data"), "plugin read a loopback service: $title")
                assertTrue(title.contains("|0|Blocked:"), "fetch was not refused as a local address: $title")
            }
            assertEquals(0, hits.get(), "the loopback service must never be contacted")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `plugin code gets the built-in TMDB key, not the user's own`() {
        val previous = TmdbSettingsRepository.snapshot().apiKey
        TmdbSettingsRepository.setApiKey("user-own-tmdb-key-for-test")
        try {
            val titles = runPlugin(
                """
                    module.exports.getStreams = async function() {
                        return [{ title: "key=" + TMDB_API_KEY + "|native=" + __get_tmdb_api_key(), url: "https://example.test/a.mp4" }];
                    };
                """.trimIndent(),
            )
            assertEquals(listOf("key=${TmdbConfig.API_KEY}|native=${TmdbConfig.API_KEY}"), titles)
            assertTrue(titles.none { it.contains("user-own-tmdb-key-for-test") })
        } finally {
            TmdbSettingsRepository.setApiKey(previous)
        }
    }

    @Test
    fun `plugin memory is limited`() {
        val titles = runPlugin(
            """
                function allocate() {
                    var keep = [];
                    for (var i = 0; i < 64; i++) {
                        var b = new ArrayBuffer(8 * 1024 * 1024);
                        new Uint8Array(b)[0] = 1;
                        keep.push(b);
                    }
                    return keep.length;
                }
                module.exports.getStreams = async function() {
                    var outcome;
                    try { outcome = "allocated=" + allocate(); } catch (e) { outcome = "refused"; }
                    return [{ title: outcome, url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf("refused"), titles)
    }

    @Test
    fun `random bytes are capped at 65536 per call`() {
        val titles = runPlugin(
            """
                module.exports.getStreams = async function() {
                    var ok = crypto.getRandomValues(new Uint8Array(65536)).length;
                    var over;
                    try { over = "allowed:" + __crypto_get_random_values_hex(65537).length; } catch (e) { over = "refused"; }
                    return [{ title: ok + "|" + over, url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
        )
        assertEquals(listOf("65536|refused"), titles)
    }

    @Test
    fun `pbkdf2 refuses oversized work and keeps normal use`() {
        val titles = runPlugin(
            """
                module.exports.getStreams = async function() {
                    function attempt(iterations, bits) {
                        try { __crypto_pbkdf2_hex("00", "00", iterations, bits, "SHA256"); return "done"; } catch (e) { return "refused"; }
                    }
                    // RFC 7914 section 11 style vector: PBKDF2-HMAC-SHA256("password", "salt", 1, 32 bytes).
                    var vector = __crypto_pbkdf2_hex("70617373776f7264", "73616c74", 1, 256, "SHA256");
                    return [{
                        title: [vector, attempt(1000000, 256), attempt(1000001, 256), attempt(1000, 4096), attempt(1000, 4104), attempt(2000000000, 256)].join("|"),
                        url: "https://example.test/a.mp4"
                    }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(
            listOf("120fb6cffcf8b32c43e7225256c4f837a86548c92ccc35480805987cb70be17b|done|refused|done|refused|refused"),
            titles,
        )
    }

    @Test
    fun `regex selectors are refused and ordinary selectors keep working`() {
        val started = System.nanoTime()
        val titles = runPlugin(
            """
                var cheerio = require('cheerio');
                module.exports.getStreams = async function() {
                    var html = '<div class="item hd"><a href="/watch/1">One</a><p>' + new Array(37).join('a') + '!</p></div>';
                    var $ = cheerio.load(html);
                    var plain = $('div.item a').attr('href') + "," + $('[class~=hd] a').text() + "," + $('div').find('a').length;
                    var regex = $('p:matches(a+)').length + "," + $('p:MATCHESOWN(a)').length + "," + $('p:matches(^(.*a){20}$)').length;
                    return [{ title: plain + "|" + regex, url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
        )
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertEquals(listOf("/watch/1,One,1|0,0,0"), titles)
        assertTrue(elapsedMs < 15_000, "regex selector took ${elapsedMs} ms")
    }

    @Test
    fun `address policy refuses local and private ranges in every form`() {
        val refused = listOf(
            "0.0.0.0", "10.1.2.3", "100.64.0.1", "127.0.0.1", "127.255.255.254", "169.254.169.254",
            "172.16.0.1", "172.31.255.255", "192.168.1.1", "224.0.0.1", "255.255.255.255",
            "::", "::1", "fe80::1", "fec0::1", "fc00::1", "fd12:3456::1", "ff02::1",
            "::ffff:127.0.0.1", "::ffff:192.168.0.10", "::127.0.0.1", "64:ff9b::a00:1", "2002:c0a8:101::1",
        )
        val allowed = listOf(
            "8.8.8.8", "93.184.216.34", "172.32.0.1", "100.128.0.1", "192.169.0.1", "11.0.0.1",
            "2606:4700:4700::1111", "::ffff:8.8.8.8", "64:ff9b::808:808", "2002:808:808::1",
        )
        refused.forEach { assertFalse(isPublicPluginFetchAddress(InetAddress.getByName(it).address), "$it must be refused") }
        allowed.forEach { assertTrue(isPublicPluginFetchAddress(InetAddress.getByName(it).address), "$it must be allowed") }
    }

    @Test
    fun `numeric host forms are read like the system resolver`() {
        fun ip(host: String) = parseNumericIpv4Host(host)?.joinToString(".") { (it.toInt() and 0xFF).toString() }
        assertEquals("127.0.0.1", ip("127.1"))
        assertEquals("127.0.0.1", ip("2130706433"))
        assertEquals("127.0.0.1", ip("0x7f.0.0.1"))
        assertEquals("127.0.0.1", ip("0177.0.0.01"))
        assertEquals("10.0.1.2", ip("10.258"))
        assertNull(ip("example.com"))
        assertNull(ip("1.2.3.4.5"))
        assertNull(ip("256.1.1.1"))
    }

    @Test
    fun `desktop target check resolves the host the request would use`() = runBlocking {
        listOf(
            "http://localhost/", "http://127.1/", "http://2130706433/", "http://[::1]:8080/",
            "http://[::ffff:7f00:1]/", "http://0/", "http://user@127.0.0.1/", "http://192.168.1.1/",
            "ftp://8.8.8.8/", "not a url",
        ).forEach { assertFalse(pluginFetchTargetIsPublic(it), "$it must be refused") }
        // Address literals need no DNS, so these stay off the network.
        listOf("https://8.8.8.8/", "http://[2606:4700:4700::1111]/dns").forEach {
            assertTrue(pluginFetchTargetIsPublic(it), "$it must be allowed")
        }
    }

    @Test
    fun `fetch checks every redirect hop`() = runBlocking {
        val privateHits = AtomicInteger()
        val privateServer = localServer(privateHits)
        val publicServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/to-private") { exchange ->
                exchange.responseHeaders.add("Location", "http://127.0.0.1:${privateServer.address.port}/private")
                exchange.sendResponseHeaders(302, -1)
                exchange.close()
            }
            createContext("/to-public") { exchange ->
                exchange.responseHeaders.add("Location", "/landing")
                exchange.sendResponseHeaders(303, -1)
                exchange.close()
            }
            createContext("/landing") { exchange ->
                val body = "${exchange.requestMethod} landing".toByteArray()
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.use { it.write(body) }
            }
            start()
        }
        try {
            val publicPort = publicServer.address.port
            // Stands in for a public site: only this one test server counts as public.
            val bridge = FetchBridge(
                isPublicTarget = { url -> url.startsWith("http://127.0.0.1:$publicPort/") },
                // The plugin client's own DNS would refuse the loopback test server.
                request = { method, url, headers, body, bytes ->
                    httpRequestRaw(method, url, headers, body, followRedirects = false, bodyBytes = bytes)
                },
            )
            suspend fun fetch(path: String, method: String = "GET", follow: Boolean = true) =
                Json.parseToJsonElement(
                    bridge.performNativeFetch("http://127.0.0.1:$publicPort$path", method, "{}", "text", "x", follow),
                ).jsonObject

            val blocked = fetch("/to-private")
            assertEquals("0", blocked["status"]!!.jsonPrimitive.content)
            assertTrue(blocked["statusText"]!!.jsonPrimitive.content.startsWith("Blocked:"), "$blocked")
            assertEquals(0, privateHits.get(), "the redirect target must never be contacted")

            val manual = fetch("/to-private", follow = false)
            assertEquals("302", manual["status"]!!.jsonPrimitive.content)

            val followed = fetch("/to-public", method = "POST")
            assertEquals("200", followed["status"]!!.jsonPrimitive.content)
            assertEquals("GET landing", followed["body"]!!.jsonPrimitive.content)
            assertEquals("http://127.0.0.1:$publicPort/landing", followed["url"]!!.jsonPrimitive.content)
        } finally {
            publicServer.stop(0)
            privateServer.stop(0)
        }
    }

    @Test
    fun `a timed-out plugin run stops its host call and frees the thread`() = runBlocking {
        fun threadsInPbkdf2() = Thread.getAllStackTraces().filter { (_, stack) ->
            stack.any { it.methodName == "pluginPbkdf2" }
        }.keys.map { it.name }

        var workerName = ""
        val started = System.nanoTime()
        assertFailsWith<TimeoutCancellationException> {
            withContext(pluginDispatcher) {
                withPluginTimeout(500) {
                    // A plugin run suspends (QuickJS awaits its promise) before its host calls.
                    yield()
                    workerName = Thread.currentThread().name
                    // The largest work the caps allow: several seconds of CPU.
                    pluginPbkdf2(ByteArray(1), ByteArray(1), 1_000_000, 4_096, "SHA256")
                }
            }
        }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertTrue(workerName.startsWith("plugin-worker-"), "ran on $workerName")
        assertTrue(elapsedMs < 3_000, "the host call ran on for ${elapsedMs} ms after a 500 ms timeout")
        assertEquals(emptyList(), threadsInPbkdf2())

        // The interrupt must not leak into the next task on that thread: hold every pool thread at once.
        val threads = 4
        val allStarted = CountDownLatch(threads)
        val flags = (0 until threads).map {
            async(pluginDispatcher) {
                allStarted.countDown()
                check(allStarted.await(10, TimeUnit.SECONDS)) { "the plugin pool has fewer than $threads threads" }
                Thread.currentThread().name.substringBefore(" @") to Thread.currentThread().isInterrupted
            }
        }.awaitAll()
        assertEquals(threads, flags.map { it.first }.toSet().size, "$flags")
        assertTrue(flags.map { it.first }.contains(workerName.substringBefore(" @")), "$flags")
        assertTrue(flags.none { it.second }, "a pool thread kept the interrupt: $flags")
    }

    @Test
    fun `a timed-out plugin stops a host call made after an await`() = runBlocking {
        val started = System.nanoTime()
        // The run ends as a cancellation: the timeout's own, or the stopped host call's when the
        // run never suspended. Callers treat both alike.
        assertFailsWith<CancellationException> {
            withContext(pluginDispatcher) {
                withPluginTimeout(1_000) {
                    JsRuntime().use {
                        CryptoBridge().register(this)
                        evaluate<Any?>(
                            """
                                (async function() {
                                    await Promise.resolve();
                                    while (true) __crypto_pbkdf2_hex("00", "00", 1000000, 4096, "SHA256");
                                })()
                            """.trimIndent(),
                        )
                    }
                }
            }
        }
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertTrue(elapsedMs < 4_000, "the plugin ran on for ${elapsedMs} ms after a 1 s timeout")
        val stillHashing = Thread.getAllStackTraces().filter { (_, stack) -> stack.any { it.methodName == "pluginPbkdf2" } }
        assertEquals(emptyList(), stillHashing.keys.map { it.name })
    }

    @Test
    fun `plugin connections use only public addresses, even if DNS changes its answer`() = runBlocking {
        val hits = AtomicInteger()
        val server = localServer(hits)
        try {
            // A name that passed the first check and now resolves to this computer.
            val rebinding = object : Dns {
                override fun lookup(hostname: String): List<InetAddress> = listOf(InetAddress.getByName("127.0.0.1"))
            }
            val client = pluginHttpClient(PluginPublicOnlyDns(delegate = rebinding))
            assertFailsWith<UnknownHostException> {
                desktopHttpRequestRaw(client, "GET", "http://rebind.test:${server.address.port}/private", emptyMap(), "")
            }
            assertEquals(0, hits.get())
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun `deep recursion ends in a JavaScript error`() {
        // The 1 MB JavaScript stack limit trips before the plugin thread's 4 MB native stack.
        val titles = runPlugin(
            """
                function down(n) { return down(n + 1) + 1; }
                module.exports.getStreams = async function() {
                    var outcome;
                    try { down(0); outcome = "returned"; } catch (e) { outcome = String(e); }
                    return [{ title: outcome, url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
        )
        // QuickJS reports it as InternalError: stack overflow.
        assertEquals(listOf("InternalError: stack overflow"), titles)
    }

    @Test
    fun `selection stops when the plugin run is interrupted`() {
        val doc = Ksoup.parse("<div>" + "<p>text</p>".repeat(100) + "</div>")
        val selector = boundedSelector("p")!!
        assertEquals(100, doc.select(selector).size)
        Thread.currentThread().interrupt()
        try {
            assertFailsWith<CancellationException> { doc.select(selector) }
        } finally {
            Thread.interrupted()
        }
    }

    /** NUVIO-BUG-188: text a plugin hands to the app is copied onto the app's heap, outside the plugin's own limit. */
    @Test
    fun `host calls refuse oversized arguments`() {
        val titles = runPlugin(
            """
                module.exports.getStreams = async function() {
                    var big = 'a'.repeat(4 * 1024 * 1024 + 2), half = 'a'.repeat(3 * 1024 * 1024);
                    function attempt(call) {
                        try { call(); return "allowed"; } catch (e) { return e instanceof RangeError ? "refused" : String(e); }
                    }
                    var out = [
                        attempt(function() { __crypto_digest_hex("SHA256", big); }),
                        attempt(function() { __crypto_digest_hex_raw("SHA256", big); }),
                        attempt(function() { __crypto_hmac_hex_raw("SHA256", "00", big); }),
                        attempt(function() { __crypto_aes_encrypt_hex("AES-CBC", "00".repeat(16), "00".repeat(16), big); }),
                        attempt(function() { __crypto_base64_decode(big); }),
                        attempt(function() { __parse_url(big); }),
                        attempt(function() { __cheerio_load(big); }),
                        attempt(function() { __crypto_digest_hex("SHA256", half, half); })
                    ];
                    try { await fetch("https://example.test/", { method: "POST", body: big }); out.push("allowed"); } catch (e) { out.push("refused"); }
                    return [{ title: out.join("|"), url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf(List(9) { "refused" }.joinToString("|")), titles)
    }

    @Test
    fun `a small array cannot smuggle large text into a host call`() {
        // Each entry is the same string inside the plugin, but the bridge would copy every one of them.
        val titles = runPlugin(
            """
                var realApply = Reflect.apply, leaked = 0;
                module.exports.getStreams = async function() {
                    var text = 'a'.repeat(1024 * 1024), list = [];
                    for (var i = 0; i < 1000; i++) list.push(text);
                    Reflect.apply = function() { leaked++; return realApply.apply(null, arguments); };
                    var outcome;
                    try { __crypto_digest_hex("SHA256", list); outcome = "allowed"; } catch (e) { outcome = "refused"; }
                    console.log(list, { nested: "value" }, new Error("logged"), null, undefined);
                    return [{ title: outcome + "|" + leaked, url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf("refused|0"), titles)
    }

    @Test
    fun `page parser limits what a plugin can keep in memory`() {
        val titles = runPlugin(
            """
                var cheerio = require('cheerio');
                module.exports.getStreams = async function() {
                    function attempt(call) {
                        try { return call(); } catch (e) { return "refused"; }
                    }
                    var parse = attempt(function() { cheerio.load('a'.repeat(2 * 1024 * 1024 + 1)); return "allowed"; });
                    // Tiny tags take about 150 bytes of heap each once parsed.
                    var tags = attempt(function() { cheerio.load('<b>'.repeat(300000)); return "allowed"; });
                    // The largest page fetch returns is 1 MB.
                    var page = cheerio.load('<p class="x">' + 'a'.repeat(1024 * 1024) + '</p>');
                    var normal = page('p.x').text().length;
                    var id = page('p.x')._elementIds[0];
                    var repeated = attempt(function() { return __cheerio_text(page._docId, (id + ',').repeat(1000)).length; });
                    var elements = attempt(function() {
                        // Each selection starts one element later, so every element gets a new id.
                        var many = cheerio.load('<p>'.repeat(200000));
                        return many('p').length + many('p:gt(0)').length + many('p:gt(1)').length;
                    });
                    return [{ title: [parse, tags, normal, repeated, elements].join("|"), url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf("refused|refused|1048576|refused|refused"), titles)
    }

    @Test
    fun `oldest parsed pages are dropped once they add up to too much text`() {
        val titles = runPlugin(
            """
                module.exports.getStreams = async function() {
                    var ids = [];
                    for (var i = 0; i < 6; i++) ids.push(__cheerio_load('<p>' + 'a'.repeat(1900000) + '</p>'));
                    var kept = ids.map(function(id) { return __cheerio_select(id, 'p') === '[]' ? 0 : 1; });
                    return [{ title: kept.join(""), url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf("001111"), titles)
    }

    @Test
    fun `a made-up page id is not kept with the found elements`() {
        val titles = runPlugin(
            """
                module.exports.getStreams = async function() {
                    var doc = __cheerio_load('<div>' + '<p>a</p>'.repeat(1000) + '</div>');
                    var div = JSON.parse(__cheerio_select(doc, 'div'))[0];
                    var forged = 'x'.repeat(1024 * 1024);
                    var found = JSON.parse(__cheerio_find(forged, div, 'p'));
                    var next = __cheerio_next(forged, found[0]), prev = __cheerio_prev(forged, found[1]);
                    var own = found.concat([next, prev]).every(function(id) { return id.indexOf(doc + ':') === 0; });
                    // The found elements go with their page once newer pages push it out.
                    for (var i = 0; i < 8; i++) __cheerio_load('<p>b</p>');
                    return [{ title: found.length + "|" + own + "|" + __cheerio_text(doc, found[0]).length, url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf("1000|true|0"), titles)
    }

    @Test
    fun `what a plugin script returns is not copied into the app`() {
        val titles = runPlugin(
            """
                module.exports.getStreams = async function() {
                    return [{ title: "ran", url: "https://example.test/a.mp4" }];
                };
                var text = 'a'.repeat(1024 * 1024), list = [];
                for (var i = 0; i < 1000; i++) list.push(text);
                return list;
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf("ran"), titles)
    }

    @Test
    fun `unfinished async calls share one text limit`() {
        val titles = runPlugin(
            """
                module.exports.getStreams = async function() {
                    var text = 'a'.repeat(3 * 1024 * 1024), started = 0, refused = 0, waits = [];
                    function start() {
                        try { waits.push(__plugin_sleep(50, text)); started++; } catch (e) { refused++; }
                    }
                    for (var i = 0; i < 100; i++) start();
                    await Promise.all(waits);
                    start();
                    return [{ title: started + "|" + refused, url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf("3|98"), titles)
    }

    @Test
    fun `logging never fails a plugin`() {
        val titles = runPlugin(
            """
                module.exports.getStreams = async function() {
                    console.log.apply(console, new Array(100).fill("item"));
                    console.log('a'.repeat(5 * 1024 * 1024));
                    var circular = {}; circular.self = circular;
                    var broken = new Error("x"); broken.toString = function() { throw new Error("no text"); };
                    console.error(circular, broken, Symbol("s"));
                    return [{ title: "logged", url: "https://example.test/a.mp4" }];
                };
            """.trimIndent(),
            limitMs = 60_000,
        )
        assertEquals(listOf("logged"), titles)
    }
}
