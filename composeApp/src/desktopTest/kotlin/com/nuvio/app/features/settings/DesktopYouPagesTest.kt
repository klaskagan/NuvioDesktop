package com.nuvio.app.features.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.core.auth.AuthRepository
import com.nuvio.app.core.auth.AuthState
import com.nuvio.app.features.profiles.NuvioProfile
import com.nuvio.app.features.profiles.ProfileRepository
import com.nuvio.app.features.profiles.ProfileState
import com.nuvio.app.features.settings.desktop.DesktopAccountSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopProfilesSettingsPage
import com.nuvio.app.features.settings.desktop.DesktopWatchPartySettingsPage
import java.io.File
import javax.imageio.ImageIO
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assume.assumeTrue
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Settings → You in the desktop redesign (design doc Pages → You): Account & sync, Profiles and
 * Watch party. Writes PNGs to build/reports/settings-you.
 * Run with -I scripts/desktop-ui-tests.init.gradle.
 */
@OptIn(ExperimentalTestApi::class)
class DesktopYouPagesTest {
    private fun requireIsolatedStorage() = assumeTrue(
        "Writes profile settings: use scripts/desktop-ui-tests.init.gradle",
        System.getProperty("nuvio.test.isolatedHome") == "true",
    )

    @Suppress("UNCHECKED_CAST")
    private fun <T> stateOf(owner: Any): MutableStateFlow<T> =
        owner.javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(owner) as MutableStateFlow<T>

    /** Seeds in-memory auth and profiles (nothing is pushed: no network calls happen here). */
    private inline fun withAccount(auth: AuthState, profiles: ProfileState, block: () -> Unit) {
        val authState = stateOf<AuthState>(AuthRepository)
        val profileState = stateOf<ProfileState>(ProfileRepository)
        val originalAuth = authState.value
        val originalProfiles = profileState.value
        try {
            authState.value = auth
            profileState.value = profiles
            block()
        } finally {
            authState.value = originalAuth
            profileState.value = originalProfiles
        }
    }

    private val viktoras = NuvioProfile(profileIndex = 1, name = "Viktoras", avatarColorHex = "#A95B6A")
    private val kids = NuvioProfile(profileIndex = 2, name = "Kids", avatarColorHex = "#2F7D64", pinEnabled = true)
    private val guest = NuvioProfile(profileIndex = 3, name = "Guest", avatarColorHex = "#4A5EA8")
    private val threeProfiles = ProfileState(profiles = listOf(viktoras, kids, guest), activeProfile = viktoras, isLoaded = true)

    private fun SkikoComposeUiTest.show(page: @Composable () -> Unit) {
        setContent { AppEnvironment { page() } }
        settle()
    }

    private fun SkikoComposeUiTest.settle() {
        mainClock.advanceTimeBy(600)
        waitForIdle()
    }

    private fun SkikoComposeUiTest.capture(name: String) {
        settle()
        val directory = File("build/reports/settings-you").apply { mkdirs() }
        // A dialog (Sign out, PIN) is its own window root: write each root.
        onAllNodes(isRoot()).fetchSemanticsNodes().indices.forEach { i ->
            val suffix = if (i == 0) "" else "-dialog$i"
            ImageIO.write(onAllNodes(isRoot())[i].captureToImage().toAwtImage(), "png", File(directory, "$name$suffix.png"))
        }
    }

    private fun SkikoComposeUiTest.count(tag: String) = onAllNodesWithTag(tag).fetchSemanticsNodes().size

    @Test fun accountShowsEmailSyncAndDangerZone() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        val email = "a.rather.long.address.for.testing@example.com"
        withAccount(AuthState.Authenticated("user", email, isAnonymous = false), threeProfiles) {
            show { DesktopAccountSettingsPage(eyebrow = "You", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            // Shown in full, never truncated.
            onNodeWithText(email, substring = true).assertExists()
            assertEquals(1, count("account_sign_out"))
            assertEquals(1, count("account_sync_now"))
            capture("account-1360")
            // Sign out asks first.
            onNodeWithTag("account_sign_out").performClick()
            settle()
            capture("account-sign-out-confirm")
        }
    }

    @Test fun anonymousAccountHasNoSyncNow() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        withAccount(AuthState.Authenticated("user", null, isAnonymous = true), threeProfiles) {
            show { DesktopAccountSettingsPage(eyebrow = "You", topInset = 64.dp, scrollToTopRequests = emptyFlow()) }
            assertEquals(0, count("account_sync_now"))
            assertEquals(1, count("account_sign_out"))
            capture("account-anonymous-1360")
        }
    }

    @Test fun profilesSwitchAsksForPinAndRemembersLast() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        withAccount(AuthState.Authenticated("user", "a@example.com", isAnonymous = false), threeProfiles) {
            var selected: NuvioProfile? = null
            var managed = 0
            show {
                DesktopProfilesSettingsPage(
                    eyebrow = "You", topInset = 64.dp, scrollToTopRequests = emptyFlow(),
                    onProfileSelected = { selected = it }, onManageProfiles = { managed++ },
                )
            }
            capture("profiles-1360")
            // The active profile does nothing, an unlocked one switches at once.
            onNodeWithTag("profiles_avatar_1").performClick()
            settle()
            assertNull(selected)
            onNodeWithTag("profiles_avatar_3").performClick()
            settle()
            assertEquals(guest, selected)
            onNodeWithTag("profiles_add").performClick()
            onNodeWithTag("profiles_edit").performClick()
            assertEquals(2, managed)
            // A locked one asks for its PIN first (the dialog then blocks the page).
            selected = null
            onNodeWithTag("profiles_avatar_2").performClick()
            settle()
            assertNull(selected)
            assertEquals(2, onAllNodes(isRoot()).fetchSemanticsNodes().size)
            capture("profiles-pin")
        }
    }

    @Test fun profilesOpenLastToggles() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        withAccount(AuthState.Authenticated("user", "a@example.com", isAnonymous = false), threeProfiles) {
            show {
                DesktopProfilesSettingsPage(
                    eyebrow = "You", topInset = 64.dp, scrollToTopRequests = emptyFlow(),
                    onProfileSelected = {}, onManageProfiles = {},
                )
            }
            val original = ProfileRepository.state.value.rememberLastProfileEnabled
            try {
                onNodeWithTag("profiles_open_last").performClick()
                settle()
                assertEquals(!original, ProfileRepository.state.value.rememberLastProfileEnabled)
            } finally {
                ProfileRepository.setRememberLastProfileEnabled(original)
            }
        }
    }

    /** The join form is today's party screen's own (user, 1 Dec 2026). */
    @Test fun watchPartyKeepsTodaysJoinForm() = runDesktopComposeUiTest(width = 1360, height = 850) {
        requireIsolatedStorage()
        show { DesktopWatchPartySettingsPage(eyebrow = "You", topInset = 64.dp, scrollToTopRequests = emptyFlow(), onOpenParty = {}) }
        mainClock.advanceTimeBy(1_500)
        onNodeWithTag("party_join").assertExists()
        assertEquals(0, count("party_current"))
        capture("watch-party-1360")
    }
}
