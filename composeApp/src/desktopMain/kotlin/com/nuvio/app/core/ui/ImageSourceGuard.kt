package com.nuvio.app.core.ui

import coil3.Extras
import coil3.Uri
import coil3.filePath
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import coil3.toUri
import com.nuvio.app.core.storage.DesktopStorage
import java.io.File
import java.nio.file.InvalidPathException
import java.nio.file.Path
import java.nio.file.Paths

/** The location [ImageSourceGuardInterceptor] let through, so a decoder can tell which image it decodes. */
internal val ImageSourceLocationKey = Extras.Key<String?>(default = null)

/**
 * Lets an image request reach only the network (http, https), inline data, the app's Compose
 * resources and the folders the app writes images into itself. Any other location, such as a local
 * path or a network share named by an addon's poster, gets an error result before a fetcher opens it.
 */
internal class ImageSourceGuardInterceptor(
    private val localRoots: () -> List<Path> = ::appImageRoots,
) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val location = imageLocationOf(request.data) ?: return chain.proceed()
        if (!isAllowedImageLocation(location, localRoots())) {
            return ErrorResult(
                image = request.error(),
                request = request,
                throwable = IllegalArgumentException("Image location is not allowed"),
            )
        }
        if (request.extras[ImageSourceLocationKey] == location) return chain.proceed()
        val stamped = request.newBuilder().apply { extras[ImageSourceLocationKey] = location }.build()
        return chain.withRequest(stamped).proceed()
    }
}

/** The location a fetcher would open for [data], or null for in-memory data (bytes, bitmaps). */
private fun imageLocationOf(data: Any): String? = when (data) {
    is String -> data
    is Uri -> data.toString()
    is File -> data.path
    is okio.Path -> data.toString()
    else -> null
}

/** Folders the app itself loads images from: its data folder and its cache folder (profile avatars, caches). */
internal fun appImageRoots(): List<Path> = listOfNotNull(
    runCatching { DesktopStorage.rootDir }.getOrNull(),
    runCatching { DesktopStorage.cacheDir }.getOrNull(),
    composeResourcesDirectory,
).plus(testFixtureRoots()).map { it.toAbsolutePath().normalize() }

/** Isolated UI test runs draw fixture images they write under the module folder or the temp folder. */
private fun testFixtureRoots(): List<Path> {
    if (System.getProperty("nuvio.test.isolatedHome") != "true") return emptyList()
    return listOfNotNull(System.getProperty("user.dir"), System.getProperty("java.io.tmpdir")).map { Paths.get(it) }
}

/** Compose resources as a folder (development runs) or as a jar entry prefix (packaged app). */
private val composeResourcesUrl: String? by lazy {
    runCatching {
        ImageSourceGuardInterceptor::class.java.classLoader?.getResource("composeResources")?.toString()
    }.getOrNull()
}

private val composeResourcesDirectory: Path? by lazy {
    composeResourcesUrl?.takeIf { it.startsWith("file:") }?.let { runCatching { Paths.get(java.net.URI(it)) }.getOrNull() }
}

private val composeResourcesJarPrefix: String? by lazy {
    composeResourcesUrl?.takeIf { it.startsWith("jar:") }?.trimEnd('/')?.plus("/")
}

internal fun isAllowedImageLocation(location: String, localRoots: List<Path> = appImageRoots()): Boolean {
    // Checked exactly as given: Coil parses the same string without trimming it.
    val value = location
    val uri = value.toUri()
    return when (uri.scheme?.lowercase()) {
        "http", "https" -> !uri.authority.isNullOrEmpty()
        "data" -> true
        "jar" -> composeResourcesJarPrefix?.let { value.startsWith(it) && ".." !in value } == true
        null, "file" -> uri.authority.isNullOrEmpty() && isInsideAppRoot(uri.filePath, localRoots)
        else -> false
    }
}

private fun isInsideAppRoot(filePath: String?, localRoots: List<Path>): Boolean {
    var path = filePath ?: return false
    // Two leading separators name a network share on Windows: never opened.
    if (path.length >= 2 && path[0] in "/\\" && path[1] in "/\\") return false
    // "/C:/..." from a Windows file URI.
    if (path.length >= 3 && path[0] in "/\\" && path[1].isLetter() && path[2] == ':') path = path.substring(1)
    val resolved = try {
        Paths.get(path)
    } catch (_: InvalidPathException) {
        return false
    }
    if (!resolved.isAbsolute) return false
    val normalized = resolved.normalize()
    return localRoots.any { normalized.startsWith(it) }
}
