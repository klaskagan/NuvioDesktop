package com.nuvio.app.core.sync

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** NUVIO-BUG-190: which side of a settings pull wins, setting by setting. */
class ProfileSettingsMergeTest {

    @Test
    fun a_change_that_was_never_sent_is_kept_and_must_be_sent() {
        val synced = features("""{"player_settings":{"a":true,"b":1}}""")
        val local = features("""{"player_settings":{"a":false,"b":1}}""")

        val merge = mergeProfileSettings(base = synced, local = local, remote = synced)

        assertEquals(local, merge.merged)
        assertTrue(merge.hasUnsentChanges)
    }

    @Test
    fun without_local_changes_the_account_wins() {
        val synced = features("""{"player_settings":{"a":true},"meta":"{\"x\":1}"}""")
        val remote = features("""{"player_settings":{"a":false},"meta":"{\"x\":2}"}""")

        val merge = mergeProfileSettings(base = synced, local = synced, remote = remote)

        assertEquals(remote, merge.merged)
        assertFalse(merge.hasUnsentChanges)
    }

    @Test
    fun without_a_known_last_sync_the_account_wins() {
        val remote = features("""{"player_settings":{"a":false}}""")

        val merge = mergeProfileSettings(base = null, local = features("""{"player_settings":{"a":true}}"""), remote = remote)

        assertEquals(remote, merge.merged)
        assertFalse(merge.hasUnsentChanges)
    }

    @Test
    fun changes_from_two_devices_are_combined_and_this_device_wins_on_the_same_setting() {
        val merge = mergeProfileSettings(
            base = features("""{"player_settings":{"mine":0,"theirs":0,"both":0},"meta":"{\"mine\":0,\"theirs\":0}"}"""),
            local = features("""{"player_settings":{"mine":1,"theirs":0,"both":1},"meta":"{\"mine\":1,\"theirs\":0}"}"""),
            remote = features("""{"player_settings":{"mine":0,"theirs":2,"both":2},"meta":"{\"mine\":0,\"theirs\":2}"}"""),
        )

        assertEquals(
            features("""{"player_settings":{"mine":1,"theirs":2,"both":1},"meta":"{\"mine\":1,\"theirs\":2}"}"""),
            merge.merged,
        )
        assertTrue(merge.hasUnsentChanges)
    }

    @Test
    fun a_change_the_account_already_has_is_not_sent_again() {
        val changed = features("""{"player_settings":{"a":false}}""")

        val merge = mergeProfileSettings(base = features("""{"player_settings":{"a":true}}"""), local = changed, remote = changed)

        assertFalse(merge.hasUnsentChanges)
    }

    @Test
    fun a_setting_put_back_to_its_default_stays_removed() {
        val synced = features("""{"theme_settings":{"a":1,"b":1}}""")

        val merge = mergeProfileSettings(base = synced, local = features("""{"theme_settings":{"a":1}}"""), remote = synced)

        assertEquals(features("""{"theme_settings":{"a":1}}"""), merge.merged)
    }

    @Test
    fun a_store_that_lost_its_settings_is_restored_and_does_not_empty_the_account() {
        val synced = features("""{"player_settings":{"a":true},"meta":"{\"x\":1}","board":["one"]}""")

        val merge = mergeProfileSettings(
            base = synced,
            local = features("""{"player_settings":{},"meta":"","board":null}"""),
            remote = synced,
        )

        assertEquals(synced, merge.merged)
        assertFalse(merge.hasUnsentChanges)
    }

    @Test
    fun a_setting_the_last_sync_did_not_know_is_sent_only_when_the_account_has_none() {
        val merge = mergeProfileSettings(
            base = features("""{"player_settings":{"a":1},"meta":""}"""),
            local = features("""{"player_settings":{"a":1,"first":1,"added":1},"meta":"{\"x\":1,\"y\":1}"}"""),
            remote = features("""{"player_settings":{"a":1,"added":2},"meta":"{\"x\":2}"}"""),
        )

        assertEquals(
            features("""{"player_settings":{"a":1,"first":1,"added":2},"meta":"{\"x\":2,\"y\":1}"}"""),
            merge.merged,
        )
    }

    @Test
    fun a_cleared_custom_poster_address_stays_cleared() {
        val synced = features("""{"custom_poster_url_pattern":"https://posters.example/{id}"}""")
        val cleared = features("""{"custom_poster_url_pattern":""}""")

        assertEquals(cleared, mergeProfileSettings(base = synced, local = cleared, remote = synced).merged)
    }

    @Test
    fun until_the_change_is_sent_it_still_counts_as_changed_at_the_next_pull() {
        val first = mergeProfileSettings(
            base = features("""{"player_settings":{"mine":0,"theirs":0}}"""),
            local = features("""{"player_settings":{"mine":1,"theirs":0}}"""),
            remote = features("""{"player_settings":{"mine":0,"theirs":2}}"""),
        )
        // The send failed. Then the other device changes its setting again.
        val second = mergeProfileSettings(
            base = first.baseUntilSent(first.merged),
            local = first.merged,
            remote = features("""{"player_settings":{"mine":0,"theirs":3}}"""),
        )

        assertEquals(features("""{"player_settings":{"mine":1,"theirs":3}}"""), second.merged)
        assertTrue(second.hasUnsentChanges)
    }

    private fun features(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject
}
