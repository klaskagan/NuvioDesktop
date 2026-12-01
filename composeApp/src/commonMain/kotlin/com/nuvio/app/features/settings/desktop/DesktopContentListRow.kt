package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.app.core.ui.NuvioAsyncImage
import com.nuvio.app.core.ui.RedesignColors
import com.nuvio.app.core.ui.RedesignDanger
import com.nuvio.app.core.ui.RedesignSwitch
import com.nuvio.app.core.ui.redesignText

/*
 * Rows for the Content pages' lists (design doc Pages → Content, generator `arow()`, `abadge()`,
 * `ibtn()`): installed addons, plugin repositories and providers. A row shows a logo, name and
 * version, status badges and one line of description. Clicking it expands the full details in
 * place (200 ms, like dependent rows). Row tools are 32 dp round buttons before the toggle.
 */

/** A status badge (`abadge`): Active is mint, Disabled is quiet, Unavailable is amber. */
internal enum class ContentBadgeKind { Plain, Ok, Off, Warn }

internal data class ContentBadge(val text: String, val kind: ContentBadgeKind = ContentBadgeKind.Plain)

@Composable
internal fun ContentBadgePill(badge: ContentBadge) {
    val (fill, text) = when (badge.kind) {
        ContentBadgeKind.Ok -> Color(0xFF78D2AA).copy(alpha = 0.14f) to Color(0xFF9FE0C2)
        ContentBadgeKind.Off -> Color.White.copy(alpha = 0.06f) to RedesignColors.textMuted
        ContentBadgeKind.Warn -> Color(0xFFF0BE5A).copy(alpha = 0.14f) to Color(0xFFF1CF86)
        ContentBadgeKind.Plain -> Color.White.copy(alpha = 0.07f) to RedesignColors.textSecondary
    }
    Box(
        Modifier.height(24.dp).clip(CircleShape).background(fill).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(badge.text, style = redesignText(12.sp, FontWeight.SemiBold, text), maxLines = 1)
    }
}

/** A 32 dp round row tool (`ibtn`): Refresh, Configure, Remove (red). */
@Composable
internal fun ContentRowTool(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
    enabled: Boolean = true,
    tag: String? = null,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val fill by animateColorAsState(
        if (hovered && enabled) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.07f),
        tween(160), label = "content_tool_fill",
    )
    val tint = if (danger) Color(0xFFF3A2A2) else RedesignColors.textSecondary
    Box(
        Modifier.size(32.dp)
            .settingsFocusRing(focused, 16.dp)
            .clip(CircleShape)
            .background(fill)
            .hoverable(interaction)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    }
}

/** The design's switch with its own hit target, for rows whose click does something else (expand). */
@Composable
internal fun ContentRowSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, label: String, enabled: Boolean = true, tag: String? = null) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Box(
        Modifier.settingsFocusRing(focused, 11.dp)
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, enabled = enabled, role = Role.Switch) { onCheckedChange(!checked) }
            .semantics {
                contentDescription = label
                toggleableState = if (checked) ToggleableState.On else ToggleableState.Off
            }
            .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
    ) {
        RedesignSwitch(checked)
    }
}

/** A 44 dp rounded logo: the image when there is one, else the icon on a tinted square. */
@Composable
internal fun ContentLogo(imageUrl: String?, fallback: ImageVector, tint: Color, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        if (!imageUrl.isNullOrBlank()) {
            NuvioAsyncImage(model = imageUrl, contentDescription = null, modifier = Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            Icon(fallback, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
        }
    }
}

/**
 * One list row of a Content page. [leading] is the grip and logo, [tools] the round buttons and
 * the toggle. [summary] is the collapsed line, [details] what the row expands to on click. While
 * [lifted] (dragged) the row rises like Home's rows: scale 1.01, a deep shadow, a solid surface.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContentListRow(
    title: String,
    first: Boolean,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    modifier: Modifier = Modifier,
    version: String? = null,
    overline: String? = null,
    badges: List<ContentBadge> = emptyList(),
    summary: String? = null,
    lifted: Boolean = false,
    expandLabel: String = title,
    tag: String? = null,
    leading: @Composable RowScope.() -> Unit = {},
    tools: @Composable RowScope.() -> Unit = {},
    details: @Composable ColumnScope.() -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val focused by interaction.collectIsFocusedAsState()
    val lift by animateFloatAsState(if (lifted) 1f else 0f, tween(220, easing = FastOutSlowInEasing), label = "content_row_lift")
    val hoverFill by animateColorAsState(
        if (hovered && !lifted) Color.White.copy(alpha = 0.04f) else Color.Transparent,
        tween(160), label = "content_row_hover",
    )
    Column(modifier.fillMaxWidth()) {
        if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(SettingsGroupLine.copy(alpha = SettingsGroupLine.alpha * (1f - lift))))
        Row(
            Modifier.fillMaxWidth()
                .graphicsLayer {
                    val scale = 1f + 0.01f * lift
                    scaleX = scale
                    scaleY = scale
                }
                .shadow((22 * lift).dp, RoundedCornerShape(14.dp), ambientColor = Color.Black, spotColor = Color.Black)
                .clip(RoundedCornerShape((14 * lift).dp))
                .background(Color(0xFF282A30).copy(alpha = 0.95f * lift))
                .background(hoverFill)
                .settingsFocusRing(focused, 12.dp)
                .hoverable(interaction)
                .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onToggleExpanded)
                .semantics { contentDescription = expandLabel }
                .then(tag?.let { Modifier.testTag(it) } ?: Modifier)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            leading()
            Column(Modifier.weight(1f)) {
                if (overline != null) {
                    Text(overline, style = redesignText(12.sp, FontWeight.SemiBold, RedesignColors.textMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        title,
                        style = redesignText(15.sp, FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (version != null) {
                        Text(version, style = redesignText(12.5.sp, color = RedesignColors.textMuted), maxLines = 1, modifier = Modifier.padding(bottom = 1.dp))
                    }
                }
                if (badges.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) { badges.forEach { ContentBadgePill(it) } }
                }
                if (summary != null && !expanded) {
                    Text(
                        summary,
                        style = redesignText(12.5.sp, color = RedesignColors.textMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(tween(200, easing = FastOutSlowInEasing)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(200, easing = FastOutSlowInEasing)) + fadeOut(tween(160)),
                ) {
                    Column(Modifier.fillMaxWidth().padding(top = 10.dp), content = details)
                }
            }
            Row(
                Modifier.padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) { tools() }
        }
    }
}

/** A line of expanded details: body text, or [error] in the danger color. */
@Composable
internal fun ContentDetailText(text: String, error: Boolean = false, muted: Boolean = false, topPadding: Dp = 0.dp) {
    Text(
        text,
        style = redesignText(
            if (muted) 12.5.sp else 13.sp,
            color = when {
                error -> RedesignDanger
                muted -> RedesignColors.textMuted
                else -> RedesignColors.textSecondary
            },
            lineHeight = 19.sp,
        ),
        modifier = Modifier.padding(top = topPadding),
    )
}

/** The Overview stats strip (`stats`): big numbers with their labels, split by hairlines. */
@Composable
internal fun ContentStats(stats: List<Pair<String, String>>, tag: String? = null) {
    Row(Modifier.fillMaxWidth().then(tag?.let { Modifier.testTag(it) } ?: Modifier)) {
        stats.forEachIndexed { index, (value, label) ->
            if (index > 0) Box(Modifier.width(1.dp).height(78.dp).background(SettingsGroupLine))
            Column(Modifier.weight(1f).padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(value, style = redesignText(26.sp, FontWeight.Bold))
                Spacer(Modifier.height(2.dp))
                Text(label, style = redesignText(13.5.sp, color = RedesignColors.textSecondary))
            }
        }
    }
}

/** An empty list inside a group: a title and one line (no addons, no repositories). */
@Composable
internal fun ContentEmptyLine(title: String, message: String?, tag: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp).then(tag?.let { Modifier.testTag(it) } ?: Modifier),
    ) {
        Text(title, style = redesignText(14.5.sp, FontWeight.SemiBold))
        if (!message.isNullOrBlank()) {
            Text(message, style = redesignText(12.5.sp, color = RedesignColors.textMuted, lineHeight = 17.sp), modifier = Modifier.padding(top = 3.dp))
        }
    }
}
