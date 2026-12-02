package com.nuvio.app.features.settings.desktop

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.flow.first

/**
 * The Settings redesign's centred dialog (sign-in flows and editors such as Custom theme): the
 * near-black panel with 22 dp corners and a hairline, 26 dp padding. It fades and settles in when
 * [shown] turns true, its height follows its content, and Esc or a click outside calls
 * [onDismissRequest]. Close it with [closeSettingsDialog] so the exit plays before it leaves.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsDialogFrame(
    shown: MutableTransitionState<Boolean>,
    onDismissRequest: () -> Unit,
    width: Dp = 460.dp,
    tag: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    com.nuvio.app.navigation.BlockDesktopHistoryGestures()
    LaunchedEffect(shown) { shown.targetState = true }
    val transition = rememberTransition(shown, label = "settings_dialog")
    val alpha by transition.animateFloat({ tween(if (targetState) 220 else 150) }, label = "settings_dialog_alpha") { if (it) 1f else 0f }
    val scale by transition.animateFloat({ tween(if (targetState) 220 else 150) }, label = "settings_dialog_scale") { if (it) 1f else 0.96f }

    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .width(width)
                .heightIn(max = 720.dp)
                .graphicsLayer {
                    this.alpha = alpha
                    scaleX = scale
                    scaleY = scale
                }
                .background(SettingsDialogFill, SettingsDialogShape)
                .border(1.dp, Color.White.copy(alpha = 0.12f), SettingsDialogShape)
                .verticalScroll(rememberScrollState())
                .animateContentSize(tween(220))
                .padding(26.dp)
                .then(tag?.let { Modifier.testTag(it) } ?: Modifier),
            content = content,
        )
    }
}

/** Plays the dialog's exit, then runs [then] (which usually removes it). */
internal suspend fun closeSettingsDialog(shown: MutableTransitionState<Boolean>, then: () -> Unit) {
    shown.targetState = false
    snapshotFlow { shown.isIdle && !shown.currentState }.first { it }
    then()
}

private val SettingsDialogShape = RoundedCornerShape(22.dp)
private val SettingsDialogFill = Color(0xF7141519)
