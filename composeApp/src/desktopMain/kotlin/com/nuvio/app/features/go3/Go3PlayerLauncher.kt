package com.nuvio.app.features.go3

import com.nuvio.app.Go3Playback
import java.io.File
import java.nio.file.Files
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
            if (action == "signout") Go3Browse.signedOut() else Go3Browse.forgetAccount()
            if (action == "signin") watchSignIn()
            runCatching { send(buildJsonObject {put("action",action)}) }.isSuccess
        }
        // Films and series only where the Go3 runtime is installed: without it nothing could play them.
        if (runCatching { runtimeFiles() }.isSuccess) {
            Go3Streams.finder = vodCatalog::find
            Go3Browse.source = Go3BrowseCatalog(accountProducts = vodCatalog::owned)
            Go3Browse.firstEpisodeUrl = vodCatalog::firstEpisodeUrl
            // A session signed in before Nuvio started shows its My lists row; a signed-out one isn't asked.
            if (Go3Browse.source?.rememberedSignedIn != false) background.launch { delay(8_000); Go3Browse.checkAccount() }
        }
        Runtime.getRuntime().addShutdownHook(Thread { synchronized(this) { process?.outputStream?.close(); process?.destroy() } })
    }
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var signInWatch: Job? = null

    /** After "Sign in" in Settings, the plan is read until the Go3 window reports a signed-in account. */
    private fun watchSignIn() {
        signInWatch?.cancel()
        signInWatch = background.launch {
            repeat(15) {
                delay(20_000)
                vodCatalog.forgetAccount()
                Go3Browse.forgetAccount()
                if (Go3Browse.ownedOrNull() != null) return@launch
            }
        }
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
        val (helper, runtime) = runtimeFiles()
        val executable = runCatching {
            Go3RuntimePaths.namedRuntime(runtime, File(support, "Go3Runtime"), ::runQuietly)
        }.getOrNull() ?: runtime
        val evidence=Files.createTempDirectory("nuvio-go3-player-").toFile()
        // Keep an existing approved development session; packaged apps use stable app data.
        val approved = Go3RuntimePaths.developmentSession(helper, File(System.getProperty("user.dir")))
        val profile=System.getenv("NUVIO_GO3_SESSION_DIR") ?: approved?.absolutePath ?: File(support,"Go3").absolutePath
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
    /** After Back in the Go3 window, Nuvio becomes the active app again (macOS picked another one). */
    private fun bringNuvioForward() {
        runCatching {
            val desktop = java.awt.Desktop.getDesktop()
            if (desktop.isSupported(java.awt.Desktop.Action.APP_REQUEST_FOREGROUND)) desktop.requestForeground(true)
        }
        java.awt.EventQueue.invokeLater {
            java.awt.Window.getWindows().firstOrNull { it.isShowing && it is java.awt.Frame }?.let { it.toFront(); it.requestFocus() }
        }
    }

    private fun runQuietly(command: List<String>): Boolean = runCatching {
        val process = ProcessBuilder(command).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        process.waitFor(60, java.util.concurrent.TimeUnit.SECONDS) && process.exitValue() == 0
    }.getOrDefault(false)

    private fun onHelperLine(line: String) {
        if (line.startsWith("{\"") && line.contains("\"kind\":\"returned\"")) {
            bringNuvioForward()
            return
        }
        if (!line.startsWith("{\"") || !line.contains("\"entitlements\"")) return
        val event = runCatching { Json.parseToJsonElement(line).jsonObject }.getOrNull() ?: return
        if (event["kind"]?.jsonPrimitive?.contentOrNull != "entitlements") return
        val request = event["request"]?.jsonPrimitive?.contentOrNull ?: return
        val waiting = entitlementRequests.remove(request) ?: return
        val ids = (event["ids"] as? JsonArray)?.mapNotNullTo(HashSet()) { it.jsonPrimitive.longOrNull }
        if (ids == null) {
            val signedOut = event["error"]?.jsonPrimitive?.contentOrNull == "signin"
            waiting.completeExceptionally(if (signedOut) Go3SignedOut() else IllegalStateException("Go3 plan unavailable"))
        }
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
