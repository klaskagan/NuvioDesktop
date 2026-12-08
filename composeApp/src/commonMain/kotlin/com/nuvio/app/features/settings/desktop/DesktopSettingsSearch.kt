package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignPillButton
import com.nuvio.app.core.ui.redesignText
import com.nuvio.app.features.addons.ManagedAddon
import com.nuvio.app.features.settings.SettingsSearchEntry
import com.nuvio.app.features.settings.needsLine
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.settings_search_count_addons
import nuvio.composeapp.generated.resources.settings_search_count_settings
import nuvio.composeapp.generated.resources.settings_search_did_you_mean
import nuvio.composeapp.generated.resources.settings_search_eyebrow
import nuvio.composeapp.generated.resources.settings_search_hand_off
import nuvio.composeapp.generated.resources.settings_search_hand_off_again
import nuvio.composeapp.generated.resources.settings_search_hint
import nuvio.composeapp.generated.resources.settings_search_needs
import nuvio.composeapp.generated.resources.settings_search_needs_choice
import nuvio.composeapp.generated.resources.settings_search_match_title
import nuvio.composeapp.generated.resources.settings_search_match_title_both
import nuvio.composeapp.generated.resources.settings_search_no_match_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val AddonDescriptionMaxChars = 110

/**
 * Settings search results (design doc "Pages", frames "Settings search" and "Settings search, no
 * matches"). Searching replaces the page: matching rows grouped by rail page ("Watch › Subtitles")
 * with the query marked, installed addons counted separately with their toggle working in place,
 * and a last row that hands the query to top-bar Search. Clicking a row or Return opens its page on that row
 * ([DesktopSettingsRowFocus]),
 * the page name opens the page. With nothing found it says so and offers close spellings.
 *
 * Every string is resolved here, outside the lazy items (see the project skill: a first
 * `stringResource` load inside scroll handling hung).
 */
@Composable
internal fun DesktopSettingsSearchResults(
    query: String,
    results: DesktopSettingsSearchResults,
    suggestions: List<String>,
    railTitles: Map<DesktopSettingsDestination, String>,
    groupLabels: Map<DesktopSettingsGroup, String>,
    topInset: Dp,
    firstResult: FocusRequester,
    onOpenEntry: (SettingsSearchEntry) -> Unit,
    onOpenPage: (DesktopSettingsDestination) -> Unit,
    onAddonEnabledChange: (ManagedAddon, Boolean) -> Unit,
    onSuggestion: (String) -> Unit,
    onHandOff: () -> Unit,
) {
    val terms = settingsSearchTerms(query)
    val quoted = query.trim()
    val settingsCount = pluralStringResource(Res.plurals.settings_search_count_settings, results.settingCount, results.settingCount)
    val addonsCount = pluralStringResource(Res.plurals.settings_search_count_addons, results.addons.size, results.addons.size)
    val title = when {
        results.isEmpty -> stringResource(Res.string.settings_search_no_match_title, quoted)
        results.addons.isEmpty() -> stringResource(Res.string.settings_search_match_title, settingsCount, quoted)
        results.groups.isEmpty() -> stringResource(Res.string.settings_search_match_title, addonsCount, quoted)
        else -> stringResource(Res.string.settings_search_match_title_both, settingsCount, addonsCount, quoted)
    }
    val hint = if (results.isEmpty) "" else stringResource(Res.string.settings_search_hint)
    val handOff = stringResource(Res.string.settings_search_hand_off, quoted)
    val again = stringResource(Res.string.settings_search_hand_off_again)
    val didYouMean = stringResource(Res.string.settings_search_did_you_mean)
    val needsPattern = stringResource(Res.string.settings_search_needs, "\u0000")
    val needsChoicePattern = stringResource(Res.string.settings_search_needs_choice, "\u0000", "\u0001")
    fun crumb(destination: DesktopSettingsDestination): String =
        listOfNotNull(destination.group?.let(groupLabels::get), railTitles[destination]).joinToString(" › ")
    val crumbs = (results.groups.map { it.destination } + DesktopSettingsDestination.Addons).associateWith(::crumb)

    DesktopSettingsLegacyPageLayout(
        eyebrow = stringResource(Res.string.settings_search_eyebrow),
        title = title,
        description = hint,
        topInset = topInset,
    ) {
        results.groups.forEachIndexed { groupIndex, group ->
            item(key = "search_${group.destination.name}") {
                Column(Modifier.fillMaxWidth().animateItem(fadeInSpec = tween(220), placementSpec = tween(260, easing = FastOutSlowInEasing), fadeOutSpec = tween(160))) {
                    SearchCrumb(crumbs.getValue(group.destination), onClick = { onOpenPage(group.destination) }, tag = "settings_search_page_${group.destination.name}")
                    SettingsRowGroup {
                        group.entries.forEachIndexed { index, entry ->
                            SettingsRow(
                                title = entry.title,
                                // A row a switch or choice hides says which setting shows it.
                                description = entry.needsLine(needsPattern, needsChoicePattern)
                                    ?: entry.description.ifBlank { entry.section }.ifBlank { null },
                                first = index == 0,
                                onClick = { onOpenEntry(entry) },
                                role = Role.Button,
                                highlight = terms,
                                focusRequester = if (groupIndex == 0 && index == 0) firstResult else null,
                                tag = "settings_search_row_${entry.key}",
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = RedesignColors.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        if (results.addons.isNotEmpty()) {
            item(key = "search_addons") {
                Column(Modifier.fillMaxWidth().animateItem(fadeInSpec = tween(220), placementSpec = tween(260, easing = FastOutSlowInEasing), fadeOutSpec = tween(160))) {
                    SearchCrumb(crumbs.getValue(DesktopSettingsDestination.Addons), onClick = { onOpenPage(DesktopSettingsDestination.Addons) }, tag = "settings_search_page_addons")
                    SettingsRowGroup {
                        results.addons.forEachIndexed { index, addon ->
                            SettingsToggleRow(
                                title = addon.displayTitle,
                                checked = addon.enabled,
                                onCheckedChange = { onAddonEnabledChange(addon, it) },
                                description = addon.manifest?.description?.trim()?.ifBlank { null }?.let { text ->
                                    if (text.length <= AddonDescriptionMaxChars) text else text.take(AddonDescriptionMaxChars).trimEnd() + "…"
                                },
                                first = index == 0,
                                highlight = terms,
                                focusRequester = if (results.groups.isEmpty() && index == 0) firstResult else null,
                                tag = "settings_search_addon_${addon.manifestUrl}",
                            )
                        }
                    }
                }
            }
        }
        if (results.isEmpty) {
            item(key = "search_empty") {
                SearchNoMatch(
                    didYouMean = didYouMean,
                    suggestions = suggestions,
                    handOff = handOff,
                    onSuggestion = onSuggestion,
                    onHandOff = onHandOff,
                    modifier = Modifier.animateItem(fadeInSpec = tween(220), fadeOutSpec = tween(160)),
                )
            }
        } else {
            item(key = "search_hand_off") {
                SearchHandOffRow(
                    text = handOff,
                    again = again,
                    onClick = onHandOff,
                    modifier = Modifier.animateItem(fadeInSpec = tween(220), placementSpec = tween(260, easing = FastOutSlowInEasing), fadeOutSpec = tween(160)),
                )
            }
        }
    }
}

/** A group's "Watch › Subtitles" heading (`.sec`), which opens the page. */
@Composable
private fun SearchCrumb(text: String, onClick: () -> Unit, tag: String) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val ink by animateColorAsState(if (hovered || focused) RedesignColors.textPrimary else RedesignColors.textSecondary, tween(160), label = "search_crumb")
    Text(
        text,
        style = redesignText(13.sp, FontWeight.SemiBold, ink),
        modifier = Modifier.padding(start = 4.dp, top = 6.dp, bottom = 8.dp)
            .settingsFocusRing(focused, 6.dp)
            .clip(RoundedCornerShape(6.dp))
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag(tag),
    )
}

/** The ⌘F shortcut chip (`.kbd`). */
@Composable
private fun KeyChip(text: String) {
    Box(
        Modifier.heightIn(min = 20.dp).widthIn(min = 22.dp).clip(RoundedCornerShape(5.dp))
            .background(Color.White.copy(alpha = 0.10f)).padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = redesignText(11.sp, FontWeight.SemiBold, RedesignColors.textSecondary))
    }
}

/** The last row: hands the query to top-bar Search (same as ⌘F again). */
@Composable
private fun SearchHandOffRow(text: String, again: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val fill by animateColorAsState(Color.White.copy(alpha = if (hovered) 0.07f else 0.04f), tween(160), label = "search_hand_off")
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().padding(top = 2.dp)
            .settingsFocusRing(focused, 14.dp)
            .clip(shape).background(fill).border(1.dp, RedesignColors.hairline, shape)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag("settings_search_hand_off")
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = RedesignColors.textSecondary, modifier = Modifier.size(17.dp))
        Text(text, style = redesignText(14.sp), modifier = Modifier.weight(1f))
        KeyChip(if (com.nuvio.app.isMacOs) "⌘F" else "Ctrl+F")
        Text(again, style = redesignText(12.sp, color = RedesignColors.textMuted))
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = RedesignColors.textMuted, modifier = Modifier.size(16.dp))
    }
}

/** Nothing matched: close spellings as pills, and the hand-off to top-bar Search. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchNoMatch(
    didYouMean: String,
    suggestions: List<String>,
    handOff: String,
    onSuggestion: (String) -> Unit,
    onHandOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsRowGroup(modifier.testTag("settings_search_empty")) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = RedesignColors.textSecondary, modifier = Modifier.size(24.dp))
            }
            if (suggestions.isNotEmpty()) {
                Text(didYouMean, style = redesignText(14.sp, color = RedesignColors.textSecondary), modifier = Modifier.padding(top = 14.dp, bottom = 16.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    suggestions.forEach { suggestion ->
                        RedesignPillButton(
                            label = suggestion,
                            onClick = { onSuggestion(suggestion) },
                            modifier = Modifier.testTag("settings_search_suggestion_$suggestion"),
                        )
                    }
                }
            }
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val focused by interaction.collectIsFocusedAsState()
            val ink by animateColorAsState(if (hovered) Color.White else RedesignColors.textPrimary, tween(160), label = "search_empty_hand_off")
            Row(
                Modifier.padding(top = 22.dp).height(28.dp)
                    .settingsFocusRing(focused, 6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .hoverable(interaction)
                    .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onHandOff)
                    .testTag("settings_search_hand_off")
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    handOff,
                    style = redesignText(13.sp, color = ink).copy(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
                    textAlign = TextAlign.Center,
                )
                KeyChip(if (com.nuvio.app.isMacOs) "⌘F" else "Ctrl+F")
            }
        }
    }
}
