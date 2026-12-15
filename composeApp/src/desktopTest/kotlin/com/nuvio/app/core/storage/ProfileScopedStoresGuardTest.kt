package com.nuvio.app.core.storage

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Guard for the stores that keep data per profile (NUVIO-BUG-155). Profile switch, sign-out and
 * profile delete each name their stores in a hand-kept list; a store missing from one of them keeps
 * an earlier profile's or account's data. The test scans commonMain and desktopMain and fails when
 * a store is missing from a list:
 * - an object with `fun onProfileChanged(` or `fun clearLocalState(` must be reached from
 *   ProfileRepository.selectProfile and from LocalAccountDataCleaner.wipe;
 * - an object that calls `ProfileScopedKey.of(` must be reached from the profile-delete clean-up
 *   (ProfileLocalDataCleaner and PlatformProfileDataCleaner).
 * Reached: named in the list, or named in the same-named function of a reached object, or
 * dispatched there through an `Interface::function` reference. The exceptions below give their
 * reason; an exception that is no longer needed fails the test too, so the lists stay current.
 */
class ProfileScopedStoresGuardTest {

    @Test
    fun every_per_profile_store_is_reloaded_on_a_profile_switch() {
        assertCovered(
            stores = memoryStores,
            covered = reached(functionBodies(sourceOf("features/profiles/ProfileRepository.kt"), "selectProfile"), listOf("onProfileChanged")),
            exceptions = NotReloadedOnSwitch,
            list = "ProfileRepository.selectProfile",
        )
    }

    @Test
    fun every_per_profile_store_is_cleared_on_sign_out() {
        assertCovered(
            stores = memoryStores,
            covered = reached(functionBodies(sourceOf("core/storage/LocalAccountDataCleaner.kt"), "wipe"), listOf("clearLocalState", "onProfileChanged")),
            exceptions = NotClearedOnSignOut,
            list = "LocalAccountDataCleaner.wipe",
        )
    }

    @Test
    fun every_profile_scoped_store_is_removed_on_profile_delete() {
        val cleanUp = functionBodies(sourceOf("core/storage/ProfileLocalDataCleaner.kt"), "removeProfile") +
            functionBodies(sourceOf("core/storage/PlatformProfileDataCleaner.desktop.kt"), "removeProfile")
        assertCovered(
            stores = scopedKeyStores,
            covered = reached(cleanUp, listOf("removeProfile", "removeStoredProfile"), trackingStoresRemoved = true),
            exceptions = NotRemovedOnProfileDelete,
            list = "ProfileLocalDataCleaner / PlatformProfileDataCleaner",
        )
    }

    @Test
    fun profile_delete_and_create_run_the_profile_clean_up() {
        val repository = sourceOf("features/profiles/ProfileRepository.kt")
        val call = Regex("""ProfileLocalDataCleaner\.removeProfile\(""")
        assertTrue(call.findAll(functionBodies(repository, "deleteProfile")).count() >= 2, "deleteProfile runs the clean-up on the local and the signed-in path")
        assertTrue(call.containsMatchIn(functionBodies(repository, "createProfile")), "createProfile clears the index it is about to use")
    }

    private fun assertCovered(stores: List<SourceObject>, covered: Set<String>, exceptions: Map<String, String>, list: String) {
        val names = stores.map { it.name }.toSortedSet()
        assertTrue(names.size > 20, "the scan found too few stores, check the source paths: $names")
        val missing = names - covered - exceptions.keys
        val stale = exceptions.keys.filter { it !in names || it in covered }
        assertTrue(
            missing.isEmpty() && stale.isEmpty(),
            buildString {
                if (missing.isNotEmpty()) append("Missing from $list (add them, or an exception with its reason): $missing. ")
                if (stale.isNotEmpty()) append("Exceptions no longer needed, remove them: $stale.")
            },
        )
    }

    private class SourceObject(val name: String, val header: String, val body: String)

    private val sources: Map<String, String> by lazy {
        val roots = listOf("src/commonMain/kotlin", "src/desktopMain/kotlin")
        val base = listOf(File("."), File("composeApp")).first { File(it, roots.first()).isDirectory }
        roots.flatMap { root -> File(base, root).walkTopDown().filter { it.isFile && it.extension == "kt" }.toList() }
            .associate { it.invariantSeparatorsPath to stripComments(it.readText()) }
    }

    private val objects: List<SourceObject> by lazy { sources.values.flatMap(::topLevelObjects) }
    private val memoryStores by lazy { objects.filter { Regex("""\bfun\s+(onProfileChanged|clearLocalState)\s*\(""").containsMatchIn(it.body) } }
    private val scopedKeyStores by lazy { objects.filter { it.body.contains("ProfileScopedKey.of(") } }
    private val interfaces: List<Pair<String, String>> by lazy {
        sources.values.flatMap { text ->
            Regex("""\binterface\s+(\w+)(?:<[^>]*>)?\s*:\s*([^{\n]+)""").findAll(text).map { it.groupValues[1] to it.groupValues[2] }.toList()
        }
    }

    private fun sourceOf(pathEnd: String): String =
        sources.entries.single { it.key.endsWith("/com/nuvio/app/$pathEnd") }.value

    private fun refers(text: String, name: String): Boolean =
        Regex("""\b${Regex.escape(name)}\b""").containsMatchIn(text)

    /** Objects that implement [interfaceName] or an interface that extends it. */
    private fun implementers(interfaceName: String): Set<String> {
        val family = mutableSetOf(interfaceName)
        do {
            val added = interfaces.filter { (name, supertypes) -> name !in family && family.any { refers(supertypes, it) } }
            family += added.map { it.first }
        } while (added.isNotEmpty())
        return objects.filter { candidate -> family.any { refers(candidate.header, it) } }.map { it.name }.toSet()
    }

    private fun reached(root: String, functions: List<String>, trackingStoresRemoved: Boolean = false): Set<String> {
        val result = objects.filter { refers(root, it.name) }.map { it.name }.toMutableSet()
        // TrackingProviderRegistry.removeStoredProfiles calls removeStoredProfile on every tracking store.
        if (trackingStoresRemoved && root.contains("TrackingProviderRegistry.removeStoredProfiles(")) {
            result += implementers("TrackingProfileStore")
        }
        do {
            var changed = false
            objects.filter { it.name in result }.forEach { owner ->
                val text = functions.joinToString("\n") { functionBodies(owner.body, it) }
                val targets = objects.filter { it.name != owner.name && refers(text, it.name) }.map { it.name }.toMutableSet()
                Regex("""(\w+)::(\w+)""").findAll(text)
                    .filter { it.groupValues[2] in functions }
                    .forEach { targets += implementers(it.groupValues[1]) }
                if (result.addAll(targets)) changed = true
            }
        } while (changed)
        return result
    }

    private fun stripComments(text: String): String = text
        .replace(Regex("""/\*[\s\S]*?\*/"""), " ")
        .replace(Regex("""(^|\s)//.*""", RegexOption.MULTILINE), "\$1")
        .replace(Regex("""'(\\.|[^'\\])'"""), "' '")

    private fun matchingBrace(text: String, open: Int): Int {
        var depth = 0
        for (index in open until text.length) {
            when (text[index]) {
                '{' -> depth++
                '}' -> if (--depth == 0) return index
            }
        }
        return text.length - 1
    }

    private fun topLevelObjects(text: String): List<SourceObject> {
        val result = mutableListOf<SourceObject>()
        val token = Regex("""[{}]|\bobject\s+(\w+)""")
        var depth = 0
        var index = 0
        while (true) {
            val match = token.find(text, index) ?: break
            index = match.range.last + 1
            when (match.value) {
                "{" -> depth++
                "}" -> depth--
                else -> {
                    if (depth != 0) continue
                    val open = text.indexOf('{', match.range.first)
                    if (open < 0) continue
                    val header = text.substring(match.range.first, open)
                    // An object without a body: the brace found belongs to a later declaration.
                    if (Regex("""\n\s*\n|\n(internal|private|public|fun|val|object|class)\b""").containsMatchIn(header)) continue
                    val close = matchingBrace(text, open)
                    result += SourceObject(match.groupValues[1], header, text.substring(open, close + 1))
                    index = close + 1
                }
            }
        }
        return result
    }

    /** The bodies of every function [name] in [text]: a block, or an expression body on its line. */
    private fun functionBodies(text: String, name: String): String = buildString {
        Regex("""\bfun\s+$name\s*\(""").findAll(text).forEach { match ->
            var index = match.range.last + 1
            var depth = 1
            while (index < text.length && depth > 0) {
                when (text[index]) {
                    '(' -> depth++
                    ')' -> depth--
                }
                index++
            }
            val rest = text.substring(index)
            val start = rest.indexOfFirst { it == '=' || it == '{' || it == '\n' }
            if (start < 0 || rest[start] == '\n') return@forEach
            if (rest[start] == '{') {
                append(rest, start, matchingBrace(rest, start) + 1)
            } else {
                append(rest, start, rest.indexOf('\n', start).takeIf { it >= 0 } ?: rest.length)
            }
            append('\n')
        }
    }

    private companion object {
        const val SwitchGap = "Not reloaded on a profile switch (found by this guard, NUVIO-BUG-155 result): " +
            "shows the previous profile's value until a profile settings pull."
        const val SignOutGap = "Not cleared on sign-out (found by this guard, NUVIO-BUG-155 result): " +
            "keeps the signed-out account's values in memory until the next profile load."
        const val DeleteGap = "Not removed on profile delete (found by this guard, NUVIO-BUG-155 result): " +
            "a new profile that reuses the index inherits the deleted profile's values."

        val NotReloadedOnSwitch = mapOf(
            "MemberAccessRepository" to "Account-wide membership, not per profile: cleared on sign-out only.",
            "WatchProgressSourceCoordinator" to "Account-wide progress source lifecycle: cleared on sign-out only; " +
                "WatchProgressRepository reloads the profile's progress on a switch.",
            "TraktCommentsSettings" to SwitchGap,
        )

        val NotClearedOnSignOut = mapOf(
            "CustomPosterUrlRepository" to SignOutGap,
            "MdbListSettingsRepository" to SignOutGap,
            "SearchHistoryRepository" to SignOutGap,
            "TmdbSettingsRepository" to SignOutGap,
            "TraktCommentsSettings" to SignOutGap,
        )

        val NotRemovedOnProfileDelete = mapOf(
            "PlatformMdbListAuthPersistence" to "Removed through MdbListAuthStore.removeProfile (persistence.write(profileId, null)), " +
                "called from MdbListTracker.removeStoredProfile; ProfileDeleteLocalDataTest checks it.",
            "PlatformWeTrakrAuthPersistence" to "Removed through WeTrakrAuthStore.removeProfile (persistence.write(profileId, null)), " +
                "called from WeTrakrTracker.removeStoredProfile; ProfileDeleteLocalDataTest checks it.",
            "AutoSyncPreferencesDesktop" to DeleteGap,
            "BingeGroupCacheStorage" to DeleteGap,
            "CardDepthStyleStorage" to DeleteGap,
            "CollectionMobileSettingsStorage" to DeleteGap,
            "CollectionStorage" to DeleteGap,
            "ContinueWatchingEnrichmentCache" to DeleteGap,
            "ContinueWatchingEnrichmentStorage" to DeleteGap,
            "ContinueWatchingPreferencesStorage" to DeleteGap,
            "CustomPosterUrlStorage" to DeleteGap,
            "DesktopOverviewLayoutStorage" to DeleteGap,
            "DiscoverSelectionStorage" to DeleteGap,
            "EpisodeReleaseNotificationsStorage" to DeleteGap,
            "EpisodeShuffleStorage" to DeleteGap,
            "HomeCatalogSettingsStorage" to DeleteGap,
            "LibraryDisplaySettingsStorage" to DeleteGap,
            "MetaScreenSettingsStorage" to DeleteGap,
            "P2pSettingsStorage" to DeleteGap,
            "PaletteRecentsStorage" to DeleteGap,
            "PlayerTrackPreferenceStorage" to DeleteGap,
            "PosterCardStyleStorage" to DeleteGap,
            "SearchHistoryStorage" to DeleteGap,
            "SearchPreferencesStorage" to DeleteGap,
            "SeasonViewModeStorage" to DeleteGap,
            "StreamBadgeSettingsStorage" to DeleteGap,
            "ThemeSettingsStorage" to DeleteGap,
            "TrailerReelsStorage" to DeleteGap,
            "TrailerVolumeStorage" to DeleteGap,
            "TraktCommentsStorage" to DeleteGap,
            "TraktLibraryStorage" to DeleteGap,
            "TraktSettingsStorage" to DeleteGap,
        )
    }
}
