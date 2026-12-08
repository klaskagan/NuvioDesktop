package com.nuvio.app.features.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import com.nuvio.app.AppEnvironment
import com.nuvio.app.features.settings.desktop.SettingsRow
import com.nuvio.app.features.settings.desktop.SettingsRowMinLabelWidth
import org.junit.Test
import kotlin.test.assertTrue

/**
 * A wide control (a segmented group with Russian labels) beside a long description once squeezed
 * the label into a ~30 px column that wrapped one letter per line (NUVIO-BUG-71). The control now
 * goes under the label when the label would get narrower than [SettingsRowMinLabelWidth].
 */
@OptIn(ExperimentalTestApi::class)
class DesktopSettingsRowWrapTest {
    private val description = "Сопоставьте фон страницы с основным цветом фона."

    @Test
    fun aWideControlMovesUnderTheLabelInsteadOfSqueezingIt() = runDesktopComposeUiTest(width = 900, height = 600) {
        setContent {
            AppEnvironment {
                Box(Modifier.width(440.dp)) {
                    SettingsRow("Фон", description = description, first = true) {
                        Box(Modifier.width(360.dp).testTag("wide_control"))
                    }
                }
            }
        }
        waitForIdle()
        val label = onNodeWithText(description).getUnclippedBoundsInRoot()
        val control = onNodeWithTag("wide_control").getUnclippedBoundsInRoot()
        assertTrue(label.right - label.left >= SettingsRowMinLabelWidth, "label $label is squeezed")
        assertTrue(control.top >= label.bottom, "control $control should sit under the label $label")
    }

    @Test
    fun aNarrowControlStaysBesideTheLabel() = runDesktopComposeUiTest(width = 900, height = 600) {
        setContent {
            AppEnvironment {
                Box(Modifier.width(600.dp)) {
                    SettingsRow("Фон", description = description, first = true) {
                        Box(Modifier.width(120.dp).testTag("narrow_control"))
                    }
                }
            }
        }
        waitForIdle()
        val label = onNodeWithText(description).getUnclippedBoundsInRoot()
        val control = onNodeWithTag("narrow_control").getUnclippedBoundsInRoot()
        assertTrue(control.left >= label.right, "control $control should sit beside the label $label")
    }
}
