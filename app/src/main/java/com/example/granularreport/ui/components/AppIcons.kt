package com.example.granularreport.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/** The app's own icon set: 24 dp grid, 2 dp round strokes. */
object AppIcons {
    private fun icon(name: String, path: String, filled: Boolean = false): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                fill = if (filled) SolidColor(Color.Black) else null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }.build()

    val Play = icon("Play", "M8 5.5 L18.5 12 L8 18.5 Z", filled = true)
    val Stop = icon("Stop", "M7 7 H17 V17 H7 Z", filled = true)
    val Record = icon("Record", "M12 7 A5 5 0 1 1 12 17 A5 5 0 1 1 12 7 Z", filled = true)
    val Undo = icon("Undo", "M8 5 L4 9 L8 13 M4 9 H14 A5.5 5.5 0 0 1 14 20 H10")
    val Redo = icon("Redo", "M16 5 L20 9 L16 13 M20 9 H10 A5.5 5.5 0 0 0 10 20 H14")
    val More = icon("More", "M12 5 V5.01 M12 12 V12.01 M12 19 V19.01")
    val Back = icon("Back", "M20 12 H4 M10 6 L4 12 L10 18")
    val ChevronDown = icon("ChevronDown", "M6 9.5 L12 15.5 L18 9.5")
    val ArrowUp = icon("ArrowUp", "M12 19 V5 M6 11 L12 5 L18 11")
    val ArrowDown = icon("ArrowDown", "M12 5 V19 M6 13 L12 19 L18 13")
    val Close = icon("Close", "M6 6 L18 18 M18 6 L6 18")
    val Plus = icon("Plus", "M12 5 V19 M5 12 H19")
    val Check = icon("Check", "M5 12.5 L10 17.5 L19 7")
    val Search = icon("Search", "M10.5 4 A6.5 6.5 0 1 1 10.5 17 A6.5 6.5 0 1 1 10.5 4 Z M15.5 15.5 L20 20")
    val Edit = icon("Edit", "M4 20 L5 15.5 L16 4.5 L19.5 8 L8.5 19 Z")
    val Delete = icon("Delete", "M4 7 H20 M9 7 V4 H15 V7 M6.5 7 L7.5 20 H16.5 L17.5 7")
    val Power = icon("Power", "M12 3.5 V11 M7 6.5 A8 8 0 1 0 17 6.5")
    val Wave = icon("Wave", "M3 10 V14 M7.5 6 V18 M12 3 V21 M16.5 7 V17 M21 10 V14")
    val Pad = icon("Pad", "M4 4 H20 V20 H4 Z M12 10.5 A1.5 1.5 0 1 1 12 13.5 A1.5 1.5 0 1 1 12 10.5 Z")
    val Effects = icon("Effects", "M4 7 H11 M16 7 H20 M13.5 4.5 V9.5 M4 17 H7 M12 17 H20 M9.5 14.5 V19.5")
    val Library = icon("Library", "M3.5 18.5 V5.5 H9.5 L11.5 8 H20.5 V18.5 Z")
    val Grains = icon("Grains", "M6 8 V8.01 M12 5 V5.01 M18 9 V9.01 M9 13 V13.01 M15 14 V14.01 M6 18 V18.01 M12 19 V19.01 M18 18 V18.01")
}
