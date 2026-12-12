package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamAutoPlaySelectorTest {

    @Test
    fun `bingeGroup-first selects matching stream before first stream mode`() {
        val first = stream(
            addonName = "AddonA",
            url = "https://example.com/first.m3u8",
            name = "1080p",
            bingeGroup = "other-group",
        )
        val preferred = stream(
            addonName = "AddonB",
            url = "https://example.com/preferred.m3u8",
            name = "720p",
            bingeGroup = "same-group",
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(first, preferred),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "same-group",
            preferBingeGroupInSelection = true,
        )

        assertEquals(preferred, selected)
    }

    @Test
    fun `falls back to normal mode when no bingeGroup match exists`() {
        val first = stream(
            addonName = "AddonA",
            url = "https://example.com/first.m3u8",
            name = "First",
            bingeGroup = "group-a",
        )
        val second = stream(
            addonName = "AddonB",
            url = "https://example.com/second.m3u8",
            name = "Second",
            bingeGroup = "group-b",
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(first, second),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "missing-group",
            preferBingeGroupInSelection = true,
        )

        assertEquals(first, selected)
    }

    @Test
    fun `bingeGroup-first respects source and addon plugin filters`() {
        val filteredOutAddonMatch = stream(
            addonName = "AddonFilteredOut",
            url = "https://example.com/addon-match.m3u8",
            bingeGroup = "same-group",
        )
        val allowedPluginMatch = stream(
            addonName = "PluginAllowed",
            url = "https://example.com/plugin-match.m3u8",
            bingeGroup = "same-group",
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(filteredOutAddonMatch, allowedPluginMatch),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ENABLED_PLUGINS_ONLY,
            installedAddonNames = setOf("AddonFilteredOut"),
            selectedAddons = emptySet(),
            selectedPlugins = setOf("PluginAllowed"),
            preferredBingeGroup = "same-group",
            preferBingeGroupInSelection = true,
        )

        assertEquals(allowedPluginMatch, selected)
    }

    @Test
    fun `blank preferredBingeGroup behaves as disabled`() {
        val first = stream(
            addonName = "AddonA",
            url = "https://example.com/first.m3u8",
            bingeGroup = "group-a",
        )
        val second = stream(
            addonName = "AddonB",
            url = "https://example.com/second.m3u8",
            bingeGroup = "group-b",
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(first, second),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA", "AddonB"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "   ",
            preferBingeGroupInSelection = true,
        )

        assertEquals(first, selected)
    }

    @Test
    fun `manual mode remains manual even with matching bingeGroup`() {
        val matched = stream(
            addonName = "AddonA",
            url = "https://example.com/match.m3u8",
            bingeGroup = "same-group",
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(matched),
            mode = StreamAutoPlayMode.MANUAL,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("AddonA"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            preferredBingeGroup = "same-group",
            preferBingeGroupInSelection = true,
        )

        assertNull(selected)
    }

    @Test
    fun `first stream mode can select direct debrid candidate without resolved URL`() {
        val directDebrid = stream(
            addonName = "Torbox Instant",
            url = null,
            name = "TB Instant",
            directDebrid = true,
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(directDebrid),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = emptySet(),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
        )

        assertEquals(directDebrid, selected)
    }

    @Test
    fun `first stream mode does not auto select external url browser link`() {
        val external = stream(
            addonName = "External Addon",
            externalUrl = "https://example.com/watch",
            name = "Watch on site",
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(external),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("External Addon"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
        )

        assertNull(selected)
    }

    @Test
    fun `timeout evaluation keeps pending regex debrid candidate open`() {
        val pending = stream(
            addonName = "Torrentio",
            name = "The Show 1080p",
            infoHash = "hash-pending",
            cacheState = StreamDebridCacheState.CHECKING,
        )

        val evaluation = StreamAutoPlaySelector.evaluateAutoPlayStream(
            streams = listOf(pending),
            mode = StreamAutoPlayMode.REGEX_MATCH,
            regexPattern = "1080p",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("Torrentio"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            debridEnabled = true,
            activeResolverProviderId = "premiumize",
        )

        assertNull(evaluation.stream)
        assertTrue(evaluation.hasPendingDebridCandidate)
    }

    @Test
    fun `timeout evaluation still selects direct link while debrid candidate is pending`() {
        val pending = stream(
            addonName = "Torrentio",
            name = "The Show 1080p",
            infoHash = "hash-pending",
            cacheState = StreamDebridCacheState.CHECKING,
        )
        val direct = stream(
            addonName = "Direct Addon",
            url = "https://example.com/video.mp4",
            name = "The Show 1080p",
        )

        val evaluation = StreamAutoPlaySelector.evaluateAutoPlayStream(
            streams = listOf(pending, direct),
            mode = StreamAutoPlayMode.REGEX_MATCH,
            regexPattern = "1080p",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("Torrentio", "Direct Addon"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            debridEnabled = true,
            activeResolverProviderId = "premiumize",
        )

        assertEquals(direct, evaluation.stream)
        assertFalse(evaluation.hasPendingDebridCandidate)
    }

    @Test
    fun `direct debrid candidate must match active resolver`() {
        val torbox = stream(
            addonName = "Comet",
            name = "TB Instant",
            directDebrid = true,
            directDebridService = "torbox",
        )

        val evaluation = StreamAutoPlaySelector.evaluateAutoPlayStream(
            streams = listOf(torbox),
            mode = StreamAutoPlayMode.FIRST_STREAM,
            regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("Comet"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
            debridEnabled = true,
            activeResolverProviderId = "premiumize",
        )

        assertNull(evaluation.stream)
        assertFalse(evaluation.hasPendingDebridCandidate)
    }

    @Test
    fun `nested exclusions do not crash regex selection`() {
        val stream = stream(
            addonName = "Direct Addon",
            url = "https://example.com/video.mp4",
            name = "Movie 1080p WEB",
        )

        val selected = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(stream),
            mode = StreamAutoPlayMode.REGEX_MATCH,
            regexPattern = "^(?!.*\\b(CAM(?!RIP)|TS)\\b).*1080p",
            source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("Direct Addon"),
            selectedAddons = emptySet(),
            selectedPlugins = emptySet(),
        )

        assertEquals(stream, selected)
    }

    @Test
    fun `torrentio download HTTP links are excluded from all automatic candidates`() {
        val download = stream("Torrentio", url = "https://example.com/download", name = "[TB download] 1080p", bingeGroup = "current")
        val cached = stream("Torrentio", url = "https://example.com/cached", name = "[TB+] 1080p")
        for (bingeOnly in listOf(false, true)) {
            val result = StreamAutoPlaySelector.evaluateAutoPlayStream(
                streams = listOf(download, cached), mode = StreamAutoPlayMode.REGEX_MATCH,
                regexPattern = """(1080p|full\s\*hd)""", source = StreamAutoPlaySource.ALL_SOURCES,
                installedAddonNames = setOf("Torrentio"), selectedAddons = emptySet(), selectedPlugins = emptySet(),
                preferredBingeGroup = "current", preferBingeGroupInSelection = true, bingeGroupOnly = bingeOnly,
                debridEnabled = false,
            )
            assertFalse(download in result.readyStreams)
            assertEquals(if (bingeOnly) null else cached, result.stream)
            assertFalse(result.hasPendingDebridCandidate)
        }
    }

    @Test
    fun `explicit uncached status cannot pass through direct URL or P2P eligibility`() {
        for (url in listOf(null, "https://example.com/video")) {
            val uncached = stream("Torrentio", url = url, infoHash = "uncached", cacheState = StreamDebridCacheState.NOT_CACHED)
            val result = StreamAutoPlaySelector.selectAutoPlayStream(
                streams = listOf(uncached), mode = StreamAutoPlayMode.FIRST_STREAM, regexPattern = "",
                source = StreamAutoPlaySource.ALL_SOURCES, installedAddonNames = setOf("Torrentio"),
                selectedAddons = emptySet(), selectedPlugins = emptySet(),
            )
            assertNull(result)
        }
    }

    @Test
    fun `current binge group keeps priority over saved regex`() {
        val hd = stream("Torrentio", url = "https://example.com/hd", name = "1080p")
        val uhd = stream("Torrentio", url = "https://example.com/uhd", name = "2160p", bingeGroup = "chosen")
        for (prefer in listOf(false, true)) {
            val result = StreamAutoPlaySelector.selectAutoPlayStream(
                streams = listOf(uhd, hd), mode = StreamAutoPlayMode.REGEX_MATCH,
                regexPattern = """(1080p|full\s\*hd)""", source = StreamAutoPlaySource.ALL_SOURCES,
                installedAddonNames = setOf("Torrentio"), selectedAddons = emptySet(), selectedPlugins = emptySet(),
                preferredBingeGroup = "chosen", preferBingeGroupInSelection = prefer,
            )
            assertEquals(if (prefer) uhd else hd, result)
        }
    }

    @Test
    fun `remembered filename and hash use source filters and safe fallbacks`() {
        val blocked = stream("Blocked", url = "https://example.com/blocked", name = "2160p", bingeGroup = "chosen", infoHash = "remembered")
            .copy(behaviorHints = StreamBehaviorHints(bingeGroup = "chosen", filename = "remembered.mkv"))
        val download = blocked.copy(addonName = "Allowed", name = "[TB download] 2160p")
        val chosen = blocked.copy(addonName = "Allowed", name = "[TB+] 2160p", url = "https://example.com/chosen")
        val hd = stream("Allowed", url = "https://example.com/hd", name = "1080p")
        for (remembered in listOf(blocked, download, chosen)) {
            val result = StreamAutoPlaySelector.evaluateAutoPlayStream(
                streams = listOf(remembered, hd), mode = StreamAutoPlayMode.REGEX_MATCH,
                regexPattern = """(1080p|full\s\*hd)""", source = StreamAutoPlaySource.ALL_SOURCES,
                installedAddonNames = setOf("Blocked", "Allowed"), selectedAddons = setOf("Allowed"), selectedPlugins = emptySet(),
                preferredBingeGroup = "chosen", preferBingeGroupInSelection = true,
                preferredFilename = "remembered.mkv", preferredInfoHash = "remembered",
            )
            assertEquals(if (remembered == chosen) chosen else hd, result.stream)
            assertEquals(if (remembered == chosen) listOf(chosen, hd) else listOf(hd), result.readyStreams)
        }
    }

    @Test
    fun `precise remembered filename wins within a group without overriding eligibility`() {
        val first = stream("Torrentio", url = "https://example.com/first", bingeGroup = "chosen")
        val hash = first.copy(url = "https://example.com/hash", infoHash = "remembered")
        val filename = first.copy(url = "https://example.com/filename", behaviorHints = StreamBehaviorHints(bingeGroup = "chosen", filename = "Episode.mkv"))
        val result = StreamAutoPlaySelector.evaluateAutoPlayStream(
            streams = listOf(first, hash, filename), mode = StreamAutoPlayMode.MANUAL, regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES, installedAddonNames = setOf("Torrentio"),
            selectedAddons = emptySet(), selectedPlugins = emptySet(), preferredBingeGroup = "chosen",
            preferBingeGroupInSelection = true, bingeGroupOnly = true,
            preferredFilename = "episode.MKV", preferredInfoHash = "remembered",
        )
        assertEquals(filename, result.stream)
        assertEquals(listOf(filename), result.readyStreams)
    }

    @Test
    fun `unknown local debrid cache state never becomes a P2P automatic candidate`() {
        val unknown = stream("Torrentio", infoHash = "unknown", cacheState = StreamDebridCacheState.UNKNOWN)
        val result = StreamAutoPlaySelector.evaluateAutoPlayStream(
            streams = listOf(unknown), mode = StreamAutoPlayMode.FIRST_STREAM, regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES, installedAddonNames = setOf("Torrentio"),
            selectedAddons = emptySet(), selectedPlugins = emptySet(), debridEnabled = true,
            activeResolverProviderId = "premiumize",
        )
        assertNull(result.stream)
        assertFalse(result.hasPendingDebridCandidate)
    }

    @Test
    fun `stored regex accepts full hd and rejects a plain 4K stream without binge preference`() {
        val fullHd = stream("Torrentio", url = "https://example.com/full-hd", name = "Full HD")
        val uhd = stream("Torrentio", url = "https://example.com/4k", name = "2160p 4K")
        val result = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(uhd, fullHd), mode = StreamAutoPlayMode.REGEX_MATCH,
            regexPattern = """(1080p|full\s*hd)""", source = StreamAutoPlaySource.ALL_SOURCES,
            installedAddonNames = setOf("Torrentio"), selectedAddons = emptySet(), selectedPlugins = emptySet(),
        )
        assertEquals(fullHd, result)
    }

    @Test
    fun `ordinary P2P remains eligible when local debrid is disabled`() {
        val torrent = stream("Torrentio", infoHash = "torrent")
        val result = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(torrent), mode = StreamAutoPlayMode.FIRST_STREAM, regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES, installedAddonNames = setOf("Torrentio"),
            selectedAddons = emptySet(), selectedPlugins = emptySet(), debridEnabled = false,
        )
        assertEquals(if (com.nuvio.app.core.build.AppFeaturePolicy.p2pEnabled) torrent else null, result)
    }

    @Test
    fun `explicit debrid download cannot be made ready by a direct URL`() {
        val download = stream("Torrentio", url = "https://example.com/debrid", name = "1080p")
            .copy(clientResolve = StreamClientResolve(type = "debrid", service = "torbox", isCached = false))
        val result = StreamAutoPlaySelector.selectAutoPlayStream(
            streams = listOf(download), mode = StreamAutoPlayMode.FIRST_STREAM, regexPattern = "",
            source = StreamAutoPlaySource.ALL_SOURCES, installedAddonNames = setOf("Torrentio"),
            selectedAddons = emptySet(), selectedPlugins = emptySet(),
        )
        assertNull(result)
    }

    @Test
    fun `torrentio debrid results pick the first instant one for every debrid service (NUVIO-BUG-122)`() {
        // Shaped like a Torrentio response with a debrid configured: cached results keep their
        // place with "[XX+]", uncached ones are listed as "[XX download]" HTTP links. The 4K
        // download sits first, shares the remembered binge group and filename, and still loses.
        for (service in listOf("TB", "RD", "AD", "PM", "DL", "ED", "OC")) {
            val download4k = stream(
                "Torrentio TB",
                url = "https://torrentio.example/resolve/x/key/hash4k/null/0/ep1.mkv",
                name = "[$service download] Torrentio\n4k DV",
                bingeGroup = "torrentio|4k|DV",
            )
            val download1080 = stream(
                "Torrentio TB",
                url = "https://torrentio.example/resolve/x/key/hash1080dv/null/0/ep1.mkv",
                name = "[$service download] Torrentio\n1080p DV",
                bingeGroup = "torrentio|1080p|DV",
            )
            val instant = stream(
                "Torrentio TB",
                url = "https://torrentio.example/resolve/x/key/hash1080/null/0/ep1.mkv",
                name = "[$service+] Torrentio\n1080p",
                bingeGroup = "torrentio|1080p",
            )
            val result = StreamAutoPlaySelector.evaluateAutoPlayStream(
                streams = listOf(download4k, download1080, instant),
                mode = StreamAutoPlayMode.FIRST_STREAM,
                regexPattern = "",
                source = StreamAutoPlaySource.ALL_SOURCES,
                installedAddonNames = setOf("Torrentio TB"),
                selectedAddons = emptySet(),
                selectedPlugins = emptySet(),
                preferredBingeGroup = "torrentio|1080p|DV",
                preferBingeGroupInSelection = true,
            )

            assertEquals(instant, result.stream, service)
            assertEquals(listOf(instant), result.readyStreams, service)
            assertTrue(instant.isDebridServiceLink && download1080.isDebridServiceLink, service)
        }
    }

    private fun stream(
        addonName: String,
        url: String? = null,
        externalUrl: String? = null,
        name: String? = null,
        bingeGroup: String? = null,
        directDebrid: Boolean = false,
        directDebridService: String = "torbox",
        infoHash: String? = null,
        cacheState: StreamDebridCacheState? = null,
    ): StreamItem = StreamItem(
        name = name,
        url = url,
        externalUrl = externalUrl,
        infoHash = infoHash,
        addonName = addonName,
        addonId = "addon:$addonName",
        clientResolve = if (directDebrid) {
            StreamClientResolve(
                type = "debrid",
                service = directDebridService,
                isCached = true,
                infoHash = "hash",
            )
        } else {
            null
        },
        debridCacheStatus = cacheState?.let { state ->
            StreamDebridCacheStatus(
                providerId = "premiumize",
                providerName = "Premiumize",
                state = state,
            )
        },
        behaviorHints = StreamBehaviorHints(
            bingeGroup = bingeGroup,
        ),
    )
}
