package com.example.braindump.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * BrainDump icon set (24dp grid, 1.75 rounded stroke), ported from the approved prototype.
 * Drawn in code so no icon library dependency is needed. Tint with Icon(tint = ...).
 */
object BdIcons {
    val Search by lazy { icon("Search", "M17 10.5a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0", "M15.5 15.5 21 21") }
    val Close by lazy { icon("Close", "M6 6l12 12M18 6 6 18") }
    val Next by lazy { icon("Next", "m9 6 6 6-6 6") }
    val System by lazy { icon("System", "M8 3h8q2 0 2 2v14q0 2-2 2H8q-2 0-2-2V5q0-2 2-2Z", "M11 18h2") }
    val Sun by lazy { icon("Sun", "M16 12a4 4 0 1 1-8 0a4 4 0 1 1 8 0", "M12 2v2M12 20v2M2 12h2M20 12h2M5 5l1.5 1.5M17.5 17.5 19 19M5 19l1.5-1.5M17.5 6.5 19 5") }
    val Moon by lazy { icon("Moon", "M20.7 14A9 9 0 0 1 10 3.3 9 9 0 1 0 20.7 14Z") }

    val Pen: ImageVector by lazy {
        icon("BdPen", "M12 20h9", "M16.5 3.5a2.12 2.12 0 0 1 3 3L7 19l-4 1 1-4Z")
    }
    val Library: ImageVector by lazy {
        icon("BdLibrary", "m16 6 4 14", "M12 6v14", "M8 8v12", "M4 4v16")
    }
    val Settings: ImageVector by lazy {
        icon(
            "BdSettings",
            "M4 7h2.5M11.5 7H20",
            "M6.5 7a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
            "M4 17h8.5M17.5 17H20",
            "M12.5 17a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0"
        )
    }
    val Sparkle: ImageVector by lazy {
        icon(
            "BdSparkle",
            "M12 3c.6 5 2 6.4 7 7-5 .6-6.4 2-7 7-.6-5-2-6.4-7-7 5-.6 6.4-2 7-7Z",
            "M19 15.5c.2 1.6.7 2.1 2.2 2.3-1.5.2-2 .7-2.2 2.2-.2-1.5-.7-2-2.2-2.2 1.5-.2 2-.7 2.2-2.3Z"
        )
    }
    val Star: ImageVector by lazy {
        icon("BdStar", "m12 3.5 2.6 5.5 6 .8-4.4 4.2 1.1 6-5.3-2.9-5.3 2.9 1.1-6L3.4 9.8l6-.8Z")
    }
    val StarFill: ImageVector by lazy {
        icon(
            "BdStarFill",
            "m12 3.5 2.6 5.5 6 .8-4.4 4.2 1.1 6-5.3-2.9-5.3 2.9 1.1-6L3.4 9.8l6-.8Z",
            filled = true
        )
    }
    val Clock: ImageVector by lazy {
        icon("BdClock", "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0", "M12 7v5l3 2")
    }
    val Check: ImageVector by lazy {
        icon("BdCheck", "m5 12.5 4.5 4.5L19 7.5")
    }

    val Back: ImageVector by lazy { icon("BdBack", "m15 6-6 6 6 6") }
    val Bell: ImageVector by lazy {
        icon("BdBell", "M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9", "M10.3 21a1.94 1.94 0 0 0 3.4 0")
    }
    val Trash: ImageVector by lazy {
        icon("BdTrash", "M3 6h18", "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6", "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2")
    }
    val Send: ImageVector by lazy { icon("BdSend", "M12 19V5M5 12l7-7 7 7") }
    val Plus: ImageVector by lazy { icon("BdPlus", "M12 5v14M5 12h14") }

    private fun icon(name: String, vararg paths: String, filled: Boolean = false): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            for (d in paths) {
                addPath(
                    pathData = PathParser().parsePathString(d).toNodes(),
                    fill = if (filled) SolidColor(Color.Black) else null,
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = 1.75f,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round
                )
            }
        }.build()
}
