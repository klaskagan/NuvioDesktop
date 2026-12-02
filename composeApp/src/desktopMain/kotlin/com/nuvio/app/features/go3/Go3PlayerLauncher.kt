package com.nuvio.app.features.go3

import com.nuvio.app.Go3Playback
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*

/** Single local browser service. Provider credentials never cross the process protocol. */
object Go3PlayerLauncher {
    private var process: Process? = null
    private val entitlementRequests = ConcurrentHashMap<String, CompletableDeferred<Set<Long>>>()
    private val vodCatalog = Go3VodCatalog(accountProducts = ::accountProducts)
    fun install() {
        if (!System.getProperty("os.name").contains("Mac",true)) return
        Go3Playback.open = ::open
        val catalog = Go3PublicCatalog()
        Go3Catalog.loader = catalog::load
        Go3Catalog.programmeLoader = catalog::programme
        Go3Catalog.accountAction = { action ->
            vodCatalog.forgetAccount()
            runCatching { send(buildJsonObject {put("action",action)}) }.isSuccess
        }
        // Films and series only where the Go3 runtime is installed: without it nothing could play them.
        if (runCatching { runtimeFiles() }.isSuccess) Go3Streams.finder = vodCatalog::find
        Runtime.getRuntime().addShutdownHook(Thread { synchronized(this) { process?.outputStream?.close(); process?.destroy() } })
    }
    private fun runtimeFiles(): Pair<File, File> {
        val support = File(System.getProperty("user.home"), "Library/Application Support/Nuvio")
        val workingDirectory = File(System.getProperty("user.dir"))
        val helper = Go3RuntimePaths.helper(
            System.getenv("NUVIO_GO3_HELPER"),
            System.getProperty("compose.application.resources.dir"),
            workingDirectory,
        )
        val executable = Go3RuntimePaths.executable(
            System.getenv("NUVIO_GO3_ELECTRON"), support, helper, workingDirectory,
        )
        return helper to executable
    }
    @Synchronized private fun ensureStarted(): Process {
        process?.takeIf {it.isAlive}?.let {return it}
        val support = File(System.getProperty("user.home"), "Library/Application Support/Nuvio")
        val (helper, executable) = runtimeFiles()
        val evidence=Files.createTempDirectory("nuvio-go3-player-").toFile()
        // Keep an existing approved development session; packaged apps use stable app data.
        val approved = File(helper.parentFile.parentFile.parentFile,"go3-feasibility/local-session")
        val profile=System.getenv("NUVIO_GO3_SESSION_DIR") ?: if(approved.isDirectory) approved.absolutePath else
            File(support,"Go3").absolutePath
        val child=ProcessBuilder(executable.absolutePath,helper.absolutePath).apply {
            environment()["NUVIO_GO3_PROBE_DIR"]=evidence.absolutePath
            environment()["NUVIO_GO3_SESSION_DIR"]=profile
            environment()["NUVIO_GO3_SERVICE"]="1"
            redirectError(ProcessBuilder.Redirect.DISCARD)
        }.start()
        process=child
        // Drained for as long as the helper runs, so a full pipe never stalls it.
        thread(isDaemon = true, name = "go3-helper-output") {
            runCatching { child.inputStream.bufferedReader().forEachLine(::onHelperLine) }
            entitlementRequests.values.forEach { it.completeExceptionally(IllegalStateException("Go3 helper stopped")) }
        }
        return child
    }
    private fun onHelperLine(line: String) {
        if (!line.startsWith("{\"") || !line.contains("\"entitlements\"")) return
        val event = runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull() ?: return
        if (event["kind"]?.jsonPrimitive?.contentOrNull != "entitlements") return
        val request = event["request"]?.jsonPrimitive?.contentOrNull ?: return
        val waiting = entitlementRequests.remove(request) ?: return
        val ids = (event["ids"] as? JsonArray)?.mapNotNullTo(HashSet()) { it.jsonPrimitive.longOrNull }
        if (ids == null) waiting.completeExceptionally(IllegalStateException("Go3 plan unavailable"))
        else waiting.complete(ids)
    }
    /** The product IDs the signed-in Go3 account can play, read by the helper in Go3's own page. */
    private suspend fun accountProducts(): Set<Long> {
        val request = UUID.randomUUID().toString()
        val reply = CompletableDeferred<Set<Long>>()
        entitlementRequests[request] = reply
        try {
            send(buildJsonObject { put("action", "entitlements"); put("request", request) })
            return withTimeout(45_000) { reply.await() }
        } finally {
            entitlementRequests.remove(request)
        }
    }
    @Synchronized private fun send(message: JsonObject) {
        ensureStarted().outputStream.let {it.write((message.toString()+"\n").toByteArray());it.flush()}
    }
    fun open(request: Go3Playback.Request): Boolean = Go3Playback.isWatchUrl(request.url) && runCatching {
        send(buildJsonObject {
            put("action", "watch")
            put("footballKey", com.nuvio.app.features.player.FootballKeyStore.read())
            put("url", request.url)
            put("fullscreen", request.fullscreen)
            request.programmeTitle?.let { put("programmeTitle", it) }
        })
    }.isSuccess
}
