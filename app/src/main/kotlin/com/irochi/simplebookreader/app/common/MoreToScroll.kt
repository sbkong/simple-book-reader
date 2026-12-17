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
 * row fades into the [ground] it lies on, and a small arrow points that way. At an end the row has
 * been scrolled to, there is neither. A column, which stands [upright], is marked at its top and
 * bottom in the same way.
 */
@Composable
fun Modifier.showingMoreToScroll(
    scroll: ScrollState,
    upright: Boolean = false,
    ground: Color = MaterialTheme.colorScheme.surface,
): Modifier {
    val look = MoreLook(ground, MaterialTheme.colorScheme.onSurfaceVariant, upright)
    // Asked here and not while drawing, so that the row is drawn anew the moment either changes:
    // how far a row scrolls is only known once it has been laid out, after it was first drawn.
    val before = scroll.canScrollBackward
    val after = scroll.canScrollForward
    return drawWithContent {
        drawContent()
        if (before) moreAt(end = false, look)
        if (after) moreAt(end = true, look)
    }
}

/**
 * How the mark of more looks: the [ground] the row fades into, the colour of the arrow, and
 * whether what is marked stands [upright], its ends then being its top and bottom.
 */
internal class MoreLook(val ground: Color, val mark: Color, val upright: Boolean = false) {
    /** A point [along] the row and [across] it, as it lies on the screen. */
    fun at(along: Float, across: Float): Offset = if (upright) Offset(across, along) else Offset(along, across)

    /** How long a row of this [size] is, the way it runs. */
    fun long(size: Size): Float = if (upright) size.height else size.width

    /** How far it is across a row of this [size]. */
    fun across(size: Size): Float = if (upright) size.width else size.height

    /** The row fading into its ground: all ground at its [edge], nothing of it left [inward]. */
    fun fading(edge: Float, inward: Float): Brush {
        val into = listOf(ground, Color.Transparent)
        return if (upright) Brush.verticalGradient(into, edge, inward) else Brush.horizontalGradient(into, edge, inward)
    }
}

/** The fading and the arrow at one end of the row: its [end], or its beginning. */
internal fun DrawScope.moreAt(end: Boolean, look: MoreLook) {
    val across = look.across(size)
    val edge = if (end) look.long(size) else 0f
    // Toward the middle of the row: back from its end, on from its beginning.
    val inward = if (end) -1f else 1f
    val faded = edge + inward * FADE.dp.toPx()
    val room = look.at(FADE.dp.toPx(), across)
    drawRect(look.fading(edge, faded), topLeft = look.at(minOf(edge, faded), 0f), size = Size(room.x, room.y))
    // The arrow's point is toward the edge, a little way in from it.
    val reach = ARROW.dp.toPx()
    val point = edge + inward * reach
    listOf(-reach, reach).forEach { aside ->
        val to = look.at(point + inward * reach, across / 2f + aside)
        drawLine(look.mark, look.at(point, across / 2f), to, ARROW_LINE.dp.toPx(), StrokeCap.Round)
    }
}

private const val FADE = 28
private const val ARROW = 5
private const val ARROW_LINE = 1.5f
