package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

/**
 * Shows that a row goes on out of sight: at each end where there is more of it to scroll to, the
 * row fades into the ground it lies on, and a small arrow points that way. At an end the row has
 * been scrolled to, there is neither.
 */
@Composable
fun Modifier.showingMoreToScroll(scroll: ScrollState): Modifier {
    val ground = MaterialTheme.colorScheme.surface
    val mark = MaterialTheme.colorScheme.onSurfaceVariant
    // Asked here and not while drawing, so that the row is drawn anew the moment either changes:
    // how far a row scrolls is only known once it has been laid out, after it was first drawn.
    val before = scroll.canScrollBackward
    val after = scroll.canScrollForward
    return drawWithContent {
        drawContent()
        if (before) moreAt(end = false, ground, mark)
        if (after) moreAt(end = true, ground, mark)
    }
}

/** The fading and the arrow at one end of the row: its [end], or its beginning. */
internal fun DrawScope.moreAt(end: Boolean, ground: Color, mark: Color) {
    val wide = FADE.dp.toPx()
    val edge = if (end) size.width else 0f
    val inward = if (end) edge - wide else wide
    drawRect(
        Brush.horizontalGradient(listOf(ground, Color.Transparent), startX = edge, endX = inward),
        topLeft = Offset(minOf(edge, inward), 0f),
        size = Size(wide, size.height),
    )
    // The arrow's point is toward the edge, a little way in from it.
    val reach = ARROW.dp.toPx()
    val point = Offset(if (end) edge - reach else edge + reach, size.height / 2f)
    val back = if (end) -reach else reach
    listOf(-reach, reach).forEach { up ->
        drawLine(mark, point, Offset(point.x + back, point.y + up), ARROW_LINE.dp.toPx(), StrokeCap.Round)
    }
}

private const val FADE = 28
private const val ARROW = 5
private const val ARROW_LINE = 1.5f
