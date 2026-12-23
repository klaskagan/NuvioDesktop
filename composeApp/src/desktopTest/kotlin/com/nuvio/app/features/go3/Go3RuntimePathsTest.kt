package com.nuvio.app.features.go3

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Go3RuntimePathsTest {
    @Test fun packagedLaunchResolvesOutsideTheCheckout() {
        val root = Files.createTempDirectory("go3-paths-").toFile()
        try {
            val resources = root.resolve("Nuvio.app/Contents/app/resources").apply { mkdirs() }
            val helper = resources.resolve("go3").apply { mkdirs() }
            helper.resolve("main.cjs").writeText("// fixture")
            val unrelated = root.resolve("unrelated").apply { mkdirs() }
            val support = root.resolve("Application Support/Nuvio")
            val executable = support.resolve("Go3Runtime/Electron.app/Contents/MacOS/Electron")
            executable.parentFile.mkdirs()
            executable.writeText("fixture")
            executable.setExecutable(true)
            assertEquals(helper.canonicalFile, Go3RuntimePaths.helper(null, resources.path, unrelated))
            assertEquals(executable.canonicalFile, Go3RuntimePaths.executable(null, support, helper, unrelated))
        } finally { root.deleteRecursively() }
    }

    @Test fun developmentLaunchStillResolvesFromComposeApp() {
        val root = Files.createTempDirectory("go3-dev-paths-").toFile()
        try {
            val helper = root.resolve("scripts/go3-live-probe").apply { mkdirs() }
            helper.resolve("main.cjs").writeText("// fixture")
            val compose = root.resolve("composeApp").apply { mkdirs() }
            assertEquals(helper.canonicalFile, Go3RuntimePaths.helper(null, null, compose))
        } finally { root.deleteRecursively() }
    }
    @Test fun gradleRunFindsCheckoutRuntimeWithStagedHelperAndIsolatedHome() {
        val workspace = Files.createTempDirectory("go3-review-paths-").toFile()
        try {
            val checkout = workspace.resolve("NuvioDesktop")
            val source = checkout.resolve("scripts/go3-live-probe").apply { mkdirs() }
            source.resolve("main.cjs").writeText("// source")
            val compose = checkout.resolve("composeApp").apply { mkdirs() }
            val resources = compose.resolve("build/app-resources/macos")
            val staged = resources.resolve("go3").apply { mkdirs() }
            staged.resolve("main.cjs").writeText("// staged")
            val runtime = workspace.resolve("go3-feasibility/runtime/Electron.app/Contents/MacOS/Electron")
            runtime.parentFile.mkdirs()
            runtime.writeText("fixture")
            runtime.setExecutable(true)

            val helper = Go3RuntimePaths.helper(null, resources.path, compose)
            assertEquals(staged.canonicalFile, helper)
            val support = workspace.resolve("isolated-home/Library/Application Support/Nuvio")
            assertEquals(runtime.canonicalFile, Go3RuntimePaths.executable(null, support, helper, compose))
        } finally { workspace.deleteRecursively() }
    }

    /** The helper runs from a copy named Go3, so the menu bar and Dock never say Electron. */
    @Test fun runtimeRunsAsAnAppNamedGo3AndIsMadeOnce() {
        val root = Files.createTempDirectory("go3-named-").toFile()
        try {
            val app = root.resolve("runtime/Electron.app/Contents")
            val executable = app.resolve("MacOS/Electron").apply { parentFile.mkdirs(); writeText("fixture"); setExecutable(true) }
            app.resolve("Info.plist").writeText(
                """<?xml version="1.0" encoding="UTF-8"?><plist version="1.0"><dict>""" +
                    "<key>CFBundleName</key><string>Electron</string><key>CFBundleDisplayName</key><string>Electron</string>" +
                    "<key>CFBundleExecutable</key><string>Electron</string></dict></plist>",
            )
            var runs = 0
            val run = { command: List<String> ->
                runs++
                ProcessBuilder(command).redirectErrorStream(true).start().waitFor() == 0
            }
            val home = root.resolve("support/Go3Runtime")
            val named = Go3RuntimePaths.namedRuntime(executable, home, run)
            assertEquals(home.resolve("Go3.app/Contents/MacOS/Electron").canonicalFile, named?.canonicalFile)
            val plist = home.resolve("Go3.app/Contents/Info.plist").readText()
            assertTrue(plist.contains("<string>Go3</string>") && !plist.contains("<string>Electron</string><key>CFBundleDisplayName"))
            val made = runs
            assertEquals(named, Go3RuntimePaths.namedRuntime(executable, home, run))
            assertEquals("A second launch reuses the copy", made, runs)
        } finally { root.deleteRecursively() }
    }

    /** A review launch from `.claude/worktrees/<task>` finds the runtime and session beside the main checkout. */
    @Test fun worktreeReviewLaunchFindsTheWorkspaceRuntimeAndSession() {
        val workspace = Files.createTempDirectory("go3-worktree-paths-").toFile()
        try {
            val worktree = workspace.resolve("NuvioDesktop/.claude/worktrees/task")
            val source = worktree.resolve("scripts/go3-live-probe").apply { mkdirs() }
            source.resolve("main.cjs").writeText("// source")
            val compose = worktree.resolve("composeApp").apply { mkdirs() }
            val resources = compose.resolve("build/app-resources/macos")
            val staged = resources.resolve("go3").apply { mkdirs() }
            staged.resolve("main.cjs").writeText("// staged")
            val runtime = workspace.resolve("go3-feasibility/runtime/Electron.app/Contents/MacOS/Electron")
            runtime.parentFile.mkdirs()
            runtime.writeText("fixture")
            runtime.setExecutable(true)
            val session = workspace.resolve("go3-feasibility/local-session").apply { mkdirs() }

            val helper = Go3RuntimePaths.helper(null, resources.path, compose)
            val support = workspace.resolve("isolated-home/Library/Application Support/Nuvio")
            assertEquals(runtime.canonicalFile, Go3RuntimePaths.executable(null, support, helper, compose))
            assertEquals(session.canonicalFile, Go3RuntimePaths.developmentSession(helper, compose)?.canonicalFile)
        } finally { workspace.deleteRecursively() }
    }
}
