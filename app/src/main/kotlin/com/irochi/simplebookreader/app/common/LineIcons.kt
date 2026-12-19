package com.irochi.simplebookreader.app.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * The app's icons, drawn as outlines of one thickness with round ends and corners, like the
 * drawing tools' own: nothing is filled but the star of a place that is bookmarked. Each is drawn
 * on 24 squares.
 */
internal object LineIcons {
    val Close by lazy { icon("Close", "M6,6L18,18M18,6L6,18") }
    val Pin by lazy { icon("Pin", "M9,4H15L14.2,10L17,13V14.5H7V13L9.8,10ZM12,14.5V20.5") }
    val Check by lazy { icon("Check", "M5,12.5L10,17.5L19,7") }
    val Add by lazy { icon("Add", "M12,5V19M5,12H19") }
    val Back by lazy { icon("Back", "M19,12H5M11,6L5,12L11,18", mirrored = true) }
    val Forward by lazy { icon("Forward", "M5,12H19M13,6L19,12L13,18", mirrored = true) }
    val Before by lazy { icon("Before", "M14.5,6L8.5,12L14.5,18", mirrored = true) }
    val Next by lazy { icon("Next", "M9.5,6L15.5,12L9.5,18", mirrored = true) }
    val Home by lazy { icon("Home", "M4,11.5L12,4.5L20,11.5M6,10V19.5H18V10M10,19.5V14H14V19.5") }
    val Search by lazy { icon("Search", "M4,10.5a6.5,6.5 0 1,0 13,0a6.5,6.5 0 1,0 -13,0M15.3,15.3L20,20") }
    val Edit by lazy { icon("Edit", "M4,20L5,15.5L15.5,5a2.1,2.1 0 0,1 3,3L8.5,19ZM13.5,7L17,10.5") }
    val Delete by lazy { icon("Delete", "M5,7H19M9.5,7V4.5H14.5V7M7,7L8,20H16L17,7M10.5,10.5V16.5M13.5,10.5V16.5") }
    val Contents by lazy {
        icon("Contents", "M9,6.5H20M9,12H20M9,17.5H20", dots = "M4.5,6.5h0.01M4.5,12h0.01M4.5,17.5h0.01")
    }
    val Pages by lazy { icon("Pages", "M8.5,8H18.5V20H8.5ZM5.5,16.5V4.5H15") }
    val More by lazy { icon("More", "", dots = "M12,5.5h0.01M12,12h0.01M12,18.5h0.01") }
    val Star by lazy { icon("Star", STAR) }
    val StarMarked by lazy { icon("StarMarked", STAR, filled = true) }
    val Lock by lazy { icon("Lock", "$LOCK_BODY M8.5,10.5V7.5a3.5,3.5 0 0,1 7,0V10.5") }
    val LockOpen by lazy { icon("LockOpen", "$LOCK_BODY M8.5,10.5V7.5a3.5,3.5 0 0,1 6.7,-1.4") }
    val Share by lazy { icon("Share", SHARE) }
    val Settings by lazy { icon("Settings", "$COG M9.2,12a2.8,2.8 0 1,0 5.6,0a2.8,2.8 0 1,0 -5.6,0") }
}

/**
 * An icon of the lines [strokes] describes. Its [dots] are points drawn thicker, to be seen as
 * dots. [filled], the outline is filled as well. [mirrored], it turns round where writing runs
 * from right to left.
 */
private fun icon(
    name: String,
    strokes: String,
    dots: String = "",
    filled: Boolean = false,
    mirrored: Boolean = false,
): ImageVector {
    val ink = SolidColor(Color.Black)
    val builder = ImageVector.Builder(name, GRID.dp, GRID.dp, GRID, GRID, autoMirror = mirrored)
    listOf(strokes to LINE, dots to DOT).filter { it.first.isNotEmpty() }.forEach { (path, width) ->
        builder.addPath(
            pathData = PathParser().parsePathString(path).toNodes(),
            fill = ink.takeIf { filled },
            stroke = ink,
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return builder.build()
}

private const val GRID = 24f

/** As thick as the lines the drawing tools are drawn with. */
private const val LINE = 1.7f
private const val DOT = 2.6f
private const val STAR = "M12,3.5L14.6,9L20.5,9.7L16.1,13.8L17.3,19.7L12,16.7L6.7,19.7L7.9,13.8L3.5,9.7L9.4,9Z"
private const val LOCK_BODY = "M6.5,10.5h11a1.5,1.5 0 0,1 1.5,1.5v7a1.5,1.5 0 0,1 -1.5,1.5h-11" +
    "a1.5,1.5 0 0,1 -1.5,-1.5v-7a1.5,1.5 0 0,1 1.5,-1.5z"
private const val SHARE = "M8.3,11L15.7,6.6M8.3,13L15.7,17.4M15.5,5.5a2,2 0 1,0 4,0a2,2 0 1,0 -4,0" +
    "M4.5,12a2,2 0 1,0 4,0a2,2 0 1,0 -4,0M15.5,18.5a2,2 0 1,0 4,0a2,2 0 1,0 -4,0"
private const val COG = "M11.08,3.05L12.92,3.05L13.98,5.39L15.28,5.93L17.68,5.02L18.98,6.32L18.07,8.72L18.61," +
    "10.02L20.95,11.08L20.95,12.92L18.61,13.98L18.07,15.28L18.98,17.68L17.68,18.98L15.28," +
    "18.07L13.98,18.61L12.92,20.95L11.08,20.95L10.02,18.61L8.72,18.07L6.32,18.98L5.02,17." +
    "68L5.93,15.28L5.39,13.98L3.05,12.92L3.05,11.08L5.39,10.02L5.93,8.72L5.02,6.32L6.32,5" +
    ".02L8.72,5.93L10.02,5.39Z"
