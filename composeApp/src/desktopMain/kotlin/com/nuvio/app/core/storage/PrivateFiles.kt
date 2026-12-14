package com.nuvio.app.core.storage

import java.io.OutputStream
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.FileSystemException
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.PosixFilePermission
import java.nio.file.attribute.PosixFilePermissions

private val OWNER_ONLY_DIRECTORY = PosixFilePermissions.fromString("rwx------")
private val OWNER_ONLY_FILE = PosixFilePermissions.fromString("rw-------")
private val OWNER_PERMISSIONS = setOf(
    PosixFilePermission.OWNER_READ,
    PosixFilePermission.OWNER_WRITE,
    PosixFilePermission.OWNER_EXECUTE,
)

private fun Path.hasPosixModes(): Boolean = fileSystem.supportedFileAttributeViews().contains("posix")

/**
 * Creates [path] and limits it to the current user (mode 0700). Where the file system has no
 * POSIX modes (Windows), the per-user folder's own access rules apply and nothing changes.
 */
internal fun privateDirectory(path: Path) {
    require(!Files.isSymbolicLink(path))
    Files.createDirectories(path)
    if (path.hasPosixModes()) Files.setPosixFilePermissions(path, OWNER_ONLY_DIRECTORY)
}

/**
 * Limits an existing data folder to the current user: the folder becomes 0700 and each file
 * directly inside it loses its group and other permissions. Sub-folders are left as they are;
 * the folder's own mode already keeps other users out of them.
 */
internal fun restrictToOwner(directory: Path) {
    if (!directory.hasPosixModes()) return
    Files.setPosixFilePermissions(directory, OWNER_ONLY_DIRECTORY)
    Files.list(directory).use { entries ->
        entries
            .filter { Files.isRegularFile(it, LinkOption.NOFOLLOW_LINKS) }
            .forEach { entry ->
                runCatching {
                    val current = Files.getPosixFilePermissions(entry, LinkOption.NOFOLLOW_LINKS)
                    val ownerOnly = current.filterTo(mutableSetOf()) { it in OWNER_PERMISSIONS }
                    if (ownerOnly != current) Files.setPosixFilePermissions(entry, ownerOnly)
                }
            }
    }
}

/** Writes [bytes] to [path] through [privateWrite]. */
internal fun privateWrite(path: Path, bytes: ByteArray) {
    privateWrite(path) { output -> output.write(bytes) }
}

/**
 * Replaces [path] with what [write] produces, readable only by the current user (mode 0600).
 * The content goes to a temporary file in the same folder that is created 0600 before anything
 * is written into it, is forced to disk, then moved over [path], so the file is always either the
 * previous or the new complete content.
 */
internal fun privateWrite(path: Path, write: (OutputStream) -> Unit) {
    val folder = path.parent
    Files.createDirectories(folder)
    val prefix = "${path.fileName}."
    val pending = if (folder.hasPosixModes()) {
        Files.createTempFile(folder, prefix, ".tmp", PosixFilePermissions.asFileAttribute(OWNER_ONLY_FILE))
    } else {
        Files.createTempFile(folder, prefix, ".tmp")
    }
    try {
        FileChannel.open(pending, StandardOpenOption.WRITE).use { channel ->
            val output = Channels.newOutputStream(channel).buffered()
            write(output)
            output.flush()
            channel.force(true)
        }
        moveReplacing(pending, path)
    } finally {
        Files.deleteIfExists(pending)
    }
}

/**
 * Moves [source] over [target]. On Windows a replace fails while another process (a virus scanner,
 * an indexer) has the target open without delete sharing, so a failed move is retried briefly. If it
 * still fails, the content is copied into the existing target instead: not atomic, but the save is
 * not lost. If that fails too, the error goes to the caller, whose save then stays pending.
 */
private fun moveReplacing(source: Path, target: Path) {
    var attempt = 0
    while (true) {
        try {
            try {
                Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(source, target, StandardCopyOption.REPLACE_EXISTING)
            }
            return
        } catch (error: FileSystemException) {
            attempt++
            if (attempt < REPLACE_ATTEMPTS) {
                Thread.sleep(REPLACE_RETRY_STEP_MS * attempt)
                continue
            }
            if (!Files.isRegularFile(target)) throw error
            runCatching { writeInPlace(source, target) }.onFailure { inPlace ->
                error.addSuppressed(inPlace)
                throw error
            }
            return
        }
    }
}

private fun writeInPlace(source: Path, target: Path) {
    FileChannel.open(source, StandardOpenOption.READ).use { input ->
        FileChannel.open(target, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING).use { output ->
            var position = 0L
            val size = input.size()
            while (position < size) position += output.transferFrom(input, position, size - position)
            output.force(true)
        }
    }
}

private const val REPLACE_ATTEMPTS = 6
private const val REPLACE_RETRY_STEP_MS = 25L

/** Opens (and creates, mode 0600) a lock file that only the current user can read. */
internal fun openPrivateLockFile(path: Path): FileChannel {
    Files.createDirectories(path.parent)
    val options = setOf(StandardOpenOption.CREATE, StandardOpenOption.WRITE)
    return if (path.parent.hasPosixModes()) {
        FileChannel.open(path, options, PosixFilePermissions.asFileAttribute(OWNER_ONLY_FILE))
    } else {
        FileChannel.open(path, options)
    }
}
