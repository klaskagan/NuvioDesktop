package com.nuvio.app.features.player.desktop

import com.nuvio.app.features.player.PlayerControlsState
import com.nuvio.app.features.player.PlayerControlTvDevice
import com.nuvio.app.features.player.supportsFootballLineups
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

class NativePlayerControlsJsonTest {
    @Test
    fun `picture modes reach the Settings menu with the current mode`() {
        val picture = com.nuvio.app.features.player.PlayerControlPicture(
            label = "Picture",
            value = 2,
            options = listOf(
                com.nuvio.app.features.player.PlayerControlResizeOption(0, "Fit"),
                com.nuvio.app.features.player.PlayerControlResizeOption(2, "Zoom \"wide\""),
            ),
        )
        val payload = Json.parseToJsonElement(PlayerControlsState(picture = picture).toControlsJson(false) {}).jsonObject
        assertEquals("Picture", payload.getValue("pictureLabel").jsonPrimitive.content)
        assertEquals("2", payload.getValue("resizeModeValue").jsonPrimitive.content)
        val options = payload.getValue("resizeModeOptions").jsonArray.map { it.jsonObject }
        assertEquals(listOf("0", "2"), options.map { it.getValue("value").jsonPrimitive.content })
        assertEquals("Zoom \"wide\"", options[1].getValue("label").jsonPrimitive.content)
    }

    @Test
    fun `the sleep timer and Still watching reach the page`() {
        val sleep = com.nuvio.app.features.player.PlayerControlSleep(
            supported = true,
            option = "30",
            phase = "ending",
            endsAtEpochMs = 1_765_000_000_000L,
            stillWatching = true,
            stillWatchingTitle = "Still watching \"Severance\"?",
        )
        val payload = Json.parseToJsonElement(
            PlayerControlsState(moments = com.nuvio.app.features.player.PlayerControlMoments(sleep = sleep)).toControlsJson(false) {},
        ).jsonObject.getValue("sleep").jsonObject
        assertEquals("true", payload.getValue("supported").jsonPrimitive.content)
        assertEquals("30", payload.getValue("option").jsonPrimitive.content)
        assertEquals("ending", payload.getValue("phase").jsonPrimitive.content)
        assertEquals("1765000000000", payload.getValue("endsAtEpochMs").jsonPrimitive.content)
        assertEquals("Still watching \"Severance\"?", payload.getValue("stillWatchingTitle").jsonPrimitive.content)
    }

    @Test
    fun `a pending resume seek keeps the opening up`() {
        fun awaiting(value: Boolean) = Json.parseToJsonElement(
            PlayerControlsState(
                moments = com.nuvio.app.features.player.PlayerControlMoments(awaitingInitialSeek = value),
            ).toControlsJson(false) {},
        ).jsonObject.getValue("moments").jsonObject.getValue("awaitingInitialSeek").jsonPrimitive.content
        assertEquals("true", awaiting(true))
        assertEquals("false", awaiting(false))
    }

    @Test
    fun `moments reach the opening, error card, buffering and parental guide`() {
        val moments = com.nuvio.app.features.player.PlayerControlMoments(
            resumePositionMs = 1_347_000L,
            resumeTemplate = "Resuming from {time}",
            sourceStatus = "Torrentio didn’t start. Trying \"RealDebrid 4K\", 2 of 4.",
            tryNextSourceLabel = "Try RealDebrid 4K",
            tryNextSourceIndex = 3,
            rating = "TV-MA",
        )
        val payload = Json.parseToJsonElement(PlayerControlsState(moments = moments).toControlsJson(false) {}).jsonObject
        val json = payload.getValue("moments").jsonObject
        assertEquals("1347000", json.getValue("resumePositionMs").jsonPrimitive.content)
        assertEquals("Torrentio didn’t start. Trying \"RealDebrid 4K\", 2 of 4.", json.getValue("sourceStatus").jsonPrimitive.content)
        assertEquals("Try RealDebrid 4K", json.getValue("tryNextSourceLabel").jsonPrimitive.content)
        assertEquals("3", json.getValue("tryNextSourceIndex").jsonPrimitive.content)
        assertEquals("Retry", json.getValue("retryLabel").jsonPrimitive.content)
        assertEquals("Choose source", json.getValue("chooseSourceLabel").jsonPrimitive.content)
        assertEquals("Buffering {percent} %", json.getValue("bufferingPercentTemplate").jsonPrimitive.content)
        assertEquals("TV-MA", json.getValue("rating").jsonPrimitive.content)
    }

    @Test
    fun `buffering script carries the cache fill and a rounded speed`() {
        assertEquals(
            "window.playerBuffering&&window.playerBuffering({percent:42,bytesPerSecond:2340000})",
            desktopBufferingScript(42, 2_345_678L),
        )
        assertEquals(
            "window.playerBuffering&&window.playerBuffering({percent:-1,bytesPerSecond:0})",
            desktopBufferingScript(null, null),
        )
    }

    @Test
    fun `second subtitle state reaches the controls`() {
        val payload = Json.parseToJsonElement(
            PlayerControlsState(
                moments = com.nuvio.app.features.player.PlayerControlMoments(
                    secondSubtitle = com.nuvio.app.features.player.PlayerControlSecondSubtitle(
                        supported = true,
                        label = "Second subtitle",
                        mainLabel = "Main subtitle",
                        optionId = "internal:2:3",
                    ),
                ),
            ).toControlsJson(false) {},
        ).jsonObject.getValue("secondSubtitle").jsonObject
        assertEquals(true, payload.getValue("supported").jsonPrimitive.boolean)
        assertEquals("internal:2:3", payload.getValue("optionId").jsonPrimitive.content)
        assertEquals("Main subtitle", payload.getValue("mainLabel").jsonPrimitive.content)
    }

    @Test
    fun `second subtitle script keeps line breaks and escapes quotes and markup`() {
        assertEquals(
            "window.playerSecondSubtitle&&window.playerSecondSubtitle({text:\"Он сказал \\\"нет\\\"\\n\\u003c/script>\",mainLines:2})",
            desktopSecondarySubtitleScript(" Он сказал \"нет\"\r\n</script> ", 2),
        )
        assertEquals(
            "window.playerSecondSubtitle&&window.playerSecondSubtitle({text:\"\",mainLines:0})",
            desktopSecondarySubtitleScript("", 0),
        )
    }

    @Test
    fun `movie recommendation payload escapes title and session identities`() {
        val item = com.nuvio.app.features.player.PlayerControlMovieRecommendation("session:movie:tt1", "A \"movie\"\nTitle", "https://example.com/a.jpg")
        val controls = PlayerControlsState(movieRecommendationItems = listOf(item), movieRecommendationSessionKey = "session", movieRecommendationStage = 2, movieRecommendationDismissed = true)
        val payload = Json.parseToJsonElement(controls.toControlsJson(false) {}).jsonObject
        assertEquals("2", payload.getValue("movieRecommendationStage").jsonPrimitive.content)
        assertEquals(true, payload.getValue("movieRecommendationDismissed").jsonPrimitive.boolean)
        val actual = payload.getValue("movieRecommendationItems").jsonArray.single().jsonObject
        assertEquals(item.title, actual.getValue("title").jsonPrimitive.content)
        assertEquals(item.actionKey, actual.getValue("actionKey").jsonPrimitive.content)
    }

    @Test
    fun `seek bar thumbnails flag reaches the controls page and defaults off`() {
        for (enabled in listOf(false, true)) {
            val payload = Json.parseToJsonElement(PlayerControlsState(seekPreviewThumbnails = enabled).toControlsJson(false) {}).jsonObject
            assertEquals(enabled, payload.getValue("seekPreviewThumbnails").jsonPrimitive.boolean)
        }
        val defaults = Json.parseToJsonElement(PlayerControlsState().toControlsJson(false) {}).jsonObject
        assertEquals(false, defaults.getValue("seekPreviewThumbnails").jsonPrimitive.boolean, "trailers and other callers stay off")
    }

    @Test
    fun `lineups availability reaches native controls only for explicit sports types`() {
        for (type in listOf(null, "", "movie", "series", "trailer", "sport", "Sports")) {
            val state = PlayerControlsState(lineupsAvailable = supportsFootballLineups(type))
            for (fullscreen in listOf(false, true)) {
                val payload = Json.parseToJsonElement(state.toControlsJson(fullscreen) {}).jsonObject
                assertEquals(fullscreen, payload.getValue("isFullscreen").jsonPrimitive.boolean)
                assertEquals(type == "sport" || type == "Sports", payload.getValue("lineupsAvailable").jsonPrimitive.boolean)
            }
        }
    }

    @Test
    fun `controls payload parses with handoff enabled and disabled`() {
        for (enabled in listOf(false, true)) {
            val controls = PlayerControlsState(
                showTvHandoff = enabled,
                tvHandoffDevices = listOf(PlayerControlTvDevice("Sony \"Living room\"", "sony")),
                tvHandoffStatus = "Allow Nuvio → Local Network", tvHandoffReady = enabled,
                tvHandoffLabel = "Continue on \"TV\"\nNow",
            )
            val payload = Json.parseToJsonElement(controls.toControlsJson(false) {}).jsonObject
            assertEquals(enabled, payload.getValue("showTvHandoff").jsonPrimitive.boolean)
            assertEquals(controls.tvHandoffLabel, payload.getValue("tvHandoffLabel").jsonPrimitive.content)
            assertEquals(controls.tvHandoffDevices.first().name,
                payload.getValue("tvHandoffDevices").jsonArray.first().jsonObject.getValue("name").jsonPrimitive.content)
            assertEquals(controls.tvHandoffStatus, payload.getValue("tvHandoffStatus").jsonPrimitive.content)
            assertEquals(enabled, payload.getValue("tvHandoffReady").jsonPrimitive.boolean)
            assertEquals(controls.externalPlayerLabel, payload.getValue("externalPlayerLabel").jsonPrimitive.content)
        }
    }
}
