package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp

/** How a slider's track is drawn: in the panel's colours, growing into a [tint] if it has one, lying or [upright]. */
internal class TrackLook(val look: PanelLook, val tint: Color?, val upright: Boolean)

/**
 * A slider's track: a pill along the middle of the space. A plain one is grey with a row of small
 * dots; one with a tint shows the squares that stand for nothing at all, and over them the tint
 * growing from nothing to full.
 */
internal fun DrawScope.drawTrack(track: TrackLook) {
    val thick = THICK.dp.toPx()
    val pill = if (track.upright) {
        Rect(Offset((size.width - thick) / 2, 0f), Size(thick, size.height))
    } else {
        Rect(Offset(0f, (size.height - thick) / 2), Size(size.width, thick))
    }
    val round = Path().apply { addRoundRect(RoundRect(pill, CornerRadius(thick / 2))) }
    clipPath(round) {
        if (track.tint == null) drawDotted(pill, track) else drawGrowing(pill, track.tint, track.upright)
    }
}

private fun DrawScope.drawDotted(pill: Rect, track: TrackLook) {
    drawRect(track.look.track, pill.topLeft, pill.size)
    val long = if (track.upright) pill.height else pill.width
    repeat(DOTS) { index ->
        val along = long * (index + 1) / (DOTS + 1)
        val across = Offset(pill.left + along, pill.center.y)
        val at = if (track.upright) Offset(pill.center.x, pill.top + along) else across
        drawCircle(track.look.faint, DOT.dp.toPx(), at)
    }
}

/** Grey and white squares, and the tint over them: nothing where the slider is least, full where it is most. */
private fun DrawScope.drawGrowing(pill: Rect, tint: Color, upright: Boolean) {
    val square = SQUARE.dp.toPx()
    drawRect(Color.White, pill.topLeft, pill.size)
    val across = (pill.width / square).toInt() + 1
    val down = (pill.height / square).toInt() + 1
    for (row in 0 until down) {
        for (column in (row % 2) until across step 2) {
            drawRect(SQUARE_GREY, Offset(pill.left + column * square, pill.top + row * square), Size(square, square))
        }
    }
    val solid = tint.copy(alpha = 1f)
    val growing = if (upright) {
        Brush.verticalGradient(listOf(solid, Color.Transparent), pill.top, pill.bottom)
    } else {
        Brush.horizontalGradient(listOf(Color.Transparent, solid), pill.left, pill.right)
    }
    drawRect(growing, pill.topLeft, pill.size)
}

private const val SQUARE_GREY_ARGB = 0xFFBDBDC2
private val SQUARE_GREY = Color(SQUARE_GREY_ARGB)
private const val THICK = 14
private const val DOTS = 10
private const val DOT = 1.2f
private const val SQUARE = 3.5f
