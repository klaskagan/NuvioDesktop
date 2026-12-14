package com.nuvio.app.core.storage

import java.io.OutputStream
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.AtomicMoveNotSupportedException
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
        try {
            Files.move(pending, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(pending, path, StandardCopyOption.REPLACE_EXISTING)
        }
    } finally {
        Files.deleteIfExists(pending)
    }
}
