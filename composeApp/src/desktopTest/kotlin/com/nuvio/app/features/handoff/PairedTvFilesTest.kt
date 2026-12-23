package com.nuvio.app.features.handoff

import java.nio.file.Files
import java.nio.file.Path
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** NUVIO-BUG-161: the player asks for the paired TVs four times a second, so they are read once per change. */
class PairedTvFilesTest {
    private val home = System.getProperty("user.home")
    private val temporaryHome = Files.createTempDirectory("nuvio-paired-tvs")
    private val folder: Path = temporaryHome.resolve(".nuvio/tv-handoff")

    init {
        Files.createDirectories(folder)
        System.setProperty("user.home", temporaryHome.toString())
    }

    @AfterTest
    fun restoreHome() {
        System.setProperty("user.home", home)
        temporaryHome.toFile().deleteRecursively()
    }

    private fun save(vararg names: String) = Files.writeString(
        folder.resolve("devices.json"),
        Json.encodeToString(names.map { PairedTv(id = it, name = it, platform = "sony", host = "", appId = "", certificatePin = "") }),
    )

    private fun shown() = tvHandoffPlaybackView().let { view -> view.devices.map { it.name } to view.lastUsed }

    @Test
    fun theFilesAreReadAgainOnlyAfterAChange() {
        save("Bedroom", "Living room")
        Files.writeString(folder.resolve("last-used"), "Living room")
        assertEquals(listOf("Bedroom", "Living room") to 1, shown())

        // Behind the app's back: a second read of the files would show it.
        save("Unread")
        assertEquals(listOf("Bedroom", "Living room") to 1, shown())

        PairedTvFiles.change { save("Bedroom") }
        assertEquals(listOf("Bedroom") to -1, shown())
    }
}
