package com.nuvio.app.features.go3

import java.io.File

/** Packaged launches must not depend on the shell's current directory. */
internal object Go3RuntimePaths {
    fun helper(override: String?, resources: String?, workingDirectory: File): File {
        val candidates = override?.let { listOf(File(it)) } ?: buildList {
            resources?.takeIf { it.isNotBlank() }?.let { add(File(it, "go3")) }
            addAll(checkoutHelpers(workingDirectory))
        }
        return candidates.firstOrNull { File(it, "main.cjs").isFile }?.canonicalFile
            ?: error("Go3 helper unavailable. Rebuild the desktop application.")
    }

    fun executable(override: String?, support: File, helper: File, workingDirectory: File): File {
        val candidates = override?.let { listOf(File(it)) } ?: buildList {
            add(File(support, "Go3Runtime/Electron.app/Contents/MacOS/Electron"))
            workspaces(helper, workingDirectory).forEach { add(File(it, "go3-feasibility/runtime/Electron.app/Contents/MacOS/Electron")) }
        }
        return candidates.firstOrNull { it.isFile && it.canExecute() }?.canonicalFile
            ?: error("Go3 runtime unavailable. Install the local Go3 browser runtime.")
    }

    /**
     * The runtime as an app named Go3, so the menu bar and the Dock say Go3 (macOS reads the name
     * from the bundle, not from the helper's app.setName). It is an APFS clone of the runtime's
     * `.app` in [home] (no extra disk space) with only the Info.plist name changed: the bundle is
     * unsigned and the Widevine VMP signature sits in the framework, which stays as it is. Made
     * again when the runtime changes. Null when it can't be made: then the runtime runs as it is.
     */
    fun namedRuntime(executable: File, home: File, run: (List<String>) -> Boolean): File? {
        val source = executable.parentFile?.parentFile?.parentFile?.takeIf { it.name.endsWith(".app") } ?: return null
        val target = File(home, "$NAME.app")
        if (source.canonicalFile == target.canonicalFile) return executable
        val named = File(target, "Contents/MacOS/${executable.name}")
        val stamp = File(home, "$NAME.app.source")
        val origin = "${source.canonicalPath}|${executable.length()}|${executable.lastModified()}"
        if (named.isFile && named.canExecute() && stamp.isFile && stamp.readText() == origin) return named
        target.deleteRecursively()
        stamp.delete()
        if (!home.isDirectory && !home.mkdirs()) return null
        val plist = File(target, "Contents/Info.plist").path
        val made = run(listOf("cp", "-cR", source.path, target.path)) &&
            listOf("CFBundleName", "CFBundleDisplayName").all { key -> run(listOf("plutil", "-replace", key, "-string", NAME, plist)) }
        if (!made || !named.canExecute()) {
            target.deleteRecursively()
            return null
        }
        stamp.writeText(origin)
        return named
    }

    private const val NAME = "Go3"

    /** The approved development session beside the checkout, when there is one. */
    fun developmentSession(helper: File, workingDirectory: File): File? =
        workspaces(helper, workingDirectory).map { File(it, "go3-feasibility/local-session") }.firstOrNull { it.isDirectory }

    /**
     * Folders that may hold `go3-feasibility` (the runtime and session sit beside the checkout).
     * Gradle run can use a staged helper, so its path alone does not identify the checkout, and a
     * review launch from a worktree (`.claude/worktrees/<task>`) sits further down: every folder
     * above the working directory is tried as well.
     */
    private fun workspaces(helper: File, workingDirectory: File): List<File> = buildList {
        val sourceHelpers = checkoutHelpers(workingDirectory).filter { File(it, "main.cjs").isFile }
        for (source in listOf(helper) + sourceHelpers) {
            source.canonicalFile.parentFile?.parentFile?.parentFile?.let(::add)
        }
        generateSequence(workingDirectory.canonicalFile) { it.parentFile }.forEach(::add)
    }.distinct()

    private fun checkoutHelpers(workingDirectory: File): List<File> = listOf(
        File(workingDirectory, "scripts/go3-live-probe"),
        File(workingDirectory, "../scripts/go3-live-probe"),
    )
}
