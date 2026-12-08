package com.nuvio.app.core.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The player page's outline icons (`player-ui/controls.html` symbols, 24 viewBox, 1.9 round
 * strokes), for Compose surfaces that must match the page to the pixel: the desktop playback
 * opening is drawn first by Compose and then by the page, and Material's arrow and the rounded
 * fullscreen corners showed as a different icon at the handoff.
 */
internal object PlayerOutlineIcons {
    /** `#icon-back` */
    val Back: ImageVector by lazy { outline("Back", "M19 12H5M11 6l-6 6 6 6") }

    /** `#icon-fullscreen` */
    val Fullscreen: ImageVector by lazy { outline("Fullscreen", "M4.5 9V4.5H9M15 4.5h4.5V9M19.5 15v4.5H15M9 19.5H4.5V15") }

    /** `#icon-fullscreen-exit` */
    val FullscreenExit: ImageVector by lazy { outline("FullscreenExit", "M9 4.5V9H4.5M15 4.5V9h4.5M19.5 15H15v4.5M4.5 15H9v4.5") }

    /** `#icon-pip`: the page fills the small window, here it is a thick outline (a 1.9 stroke nearly fills it). */
    val PictureInPicture: ImageVector by lazy {
        outline(
            "PictureInPicture",
            "M5.9 5h12.2a2.4 2.4 0 0 1 2.4 2.4v9.2a2.4 2.4 0 0 1-2.4 2.4H5.9a2.4 2.4 0 0 1-2.4-2.4V7.4A2.4 2.4 0 0 1 5.9 5z" +
                "M13 12h4.5a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H13a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1z",
        )
    }

    /** `#icon-restore`: back from picture-in-picture, the arrow leaves the small window for the big one. */
    val PictureInPictureRestore: ImageVector by lazy {
        outline(
            "PictureInPictureRestore",
            "M5.9 5h12.2a2.4 2.4 0 0 1 2.4 2.4v9.2a2.4 2.4 0 0 1-2.4 2.4H5.9a2.4 2.4 0 0 1-2.4-2.4V7.4A2.4 2.4 0 0 1 5.9 5z" +
                "M10.5 11.5L7 8M7 11V8h3",
            filledPathData = "M13 12h4.5a1 1 0 0 1 1 1v3a1 1 0 0 1-1 1H13a1 1 0 0 1-1-1v-3a1 1 0 0 1 1-1z",
        )
    }

    private fun outline(name: String, pathData: String, filledPathData: String? = null): ImageVector =
        ImageVector.Builder(
            name = "PlayerOutline.$name",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).addPath(
            pathData = PathParser().parsePathString(pathData).toNodes(),
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).apply {
            if (filledPathData != null) {
                addPath(pathData = PathParser().parsePathString(filledPathData).toNodes(), fill = SolidColor(Color.Black))
            }
        }.build()
}
