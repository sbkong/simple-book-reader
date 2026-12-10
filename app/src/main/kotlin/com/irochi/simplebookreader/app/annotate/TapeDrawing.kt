package com.irochi.simplebookreader.app.annotate

import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.TapePattern
import com.irochi.simplebookreader.domain.annotation.covers
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

/** A tape as it is to be drawn: the line it follows on the picture, and how broad it is there. */
internal class Band(val stroke: Stroke, val spots: List<Offset>, val width: Float)

/**
 * Draws a tape. One that covers is a solid band with its pattern printed on it. One that has been
 * turned over is only a pale trace of itself with a fine edge, so that what is under it shows.
 */
internal fun DrawScope.drawTape(band: Band) {
    if (band.spots.size < 2) return
    val line = Path().apply {
        moveTo(band.spots.first().x, band.spots.first().y)
        band.spots.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val ground = Color(band.stroke.color.argb).copy(alpha = 1f)
    val strength = if (band.stroke.covers) 1f else PALE
    val whole = StrokeStyle(band.width, cap = StrokeCap.Butt, join = StrokeJoin.Round)
    drawPath(line, ground.copy(alpha = strength), style = whole)
    val outline = outlineOf(line, band.width)
    band.stroke.pattern?.let { pattern ->
        clipPath(outline) { drawMarks(pattern, outline.getBounds(), Printing(band.width, strength)) }
    }
    if (!band.stroke.covers) drawPath(outline, ground.copy(alpha = EDGE), style = StrokeStyle(EDGE_WIDTH))
}

/** The shape a broad line fills, so that a pattern can be kept inside it. */
private fun outlineOf(line: Path, width: Float): Path {
    val brush = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        strokeCap = Paint.Cap.BUTT
        strokeJoin = Paint.Join.ROUND
    }
    return android.graphics.Path().also { brush.getFillPath(line.asAndroidPath(), it) }.asComposePath()
}

/** How a pattern is printed: on a band so broad, and so strongly. */
private class Printing(val width: Float, val strength: Float)

/** One place a pattern puts a mark: its middle, the room it has, and whether it is in an odd row. */
internal class Cell(val middle: Offset, val room: Float, val odd: Boolean, val color: Color)

/** Prints the pattern over the area, mark by mark in rows; every other row is shifted by half a step. */
private fun DrawScope.drawMarks(pattern: TapePattern, area: Rect, printing: Printing) {
    val room = (printing.width * ROOM_OF_WIDTH).coerceAtLeast(SMALLEST_ROOM)
    val color = Color(pattern.marks).copy(alpha = printing.strength)
    val rows = (area.height / room).toInt() + 2
    val columns = ((area.width / room).toInt() + 2).coerceAtMost(MOST_MARKS / rows)
    for (row in 0 until rows) {
        for (column in 0 until columns) {
            val shift = if (row % 2 == 1) room / 2 else 0f
            val middle = Offset(area.left + column * room + shift, area.top + row * room)
            MARKS.getValue(pattern)(this, Cell(middle, room, row % 2 == 1, color))
        }
    }
}

/** How each pattern draws one of its marks. */
private val MARKS: Map<TapePattern, DrawScope.(Cell) -> Unit> = mapOf(
    TapePattern.CROSSES to { cell ->
        val arm = cell.room * ARM
        drawLine(cell.color, cell.middle - Offset(arm, 0f), cell.middle + Offset(arm, 0f), cell.room * FINE)
        drawLine(cell.color, cell.middle - Offset(0f, arm), cell.middle + Offset(0f, arm), cell.room * FINE)
    },
    TapePattern.STRIPES to { cell -> acrossCell(cell, cell.room * HAIR) },
    TapePattern.CHECKS to { cell ->
        drawRect(cell.color, cell.middle - Offset(cell.room / 2, cell.room / 2), Size(cell.room / 2, cell.room))
    },
    TapePattern.DOTS to { cell -> drawCircle(cell.color, cell.room * DOT, cell.middle) },
    TapePattern.GRID to { cell ->
        acrossCell(cell, cell.room * HAIR)
        downCell(cell, cell.room * HAIR)
    },
    TapePattern.BARS to { cell -> downCell(cell, cell.room * FINE) },
    TapePattern.HEARTS to { cell ->
        val arm = cell.room * ARM
        stroke(cell, cell.middle - Offset(arm, arm), cell.middle + Offset(0f, arm))
        stroke(cell, cell.middle + Offset(arm, -arm), cell.middle + Offset(0f, arm))
    },
    TapePattern.WAVES to { cell ->
        val rise = if (cell.odd) cell.room * ARM else -cell.room * ARM
        val from = cell.middle - Offset(cell.room / 2, 0f)
        drawLine(cell.color, from, cell.middle + Offset(0f, rise), cell.room * FINE, StrokeCap.Round)
        stroke(cell, cell.middle + Offset(0f, rise), from + Offset(cell.room, 0f))
    },
    TapePattern.ARCHES to { cell ->
        val corner = cell.middle - Offset(cell.room * DOT, cell.room * DOT)
        val arch = Size(cell.room * DOT * 2, cell.room * DOT * 2)
        drawArc(cell.color, HALF_TURN, HALF_TURN, useCenter = true, topLeft = corner, size = arch)
    },
)

/** A short round-ended stroke of a mark. */
private fun DrawScope.stroke(cell: Cell, from: Offset, to: Offset) =
    drawLine(cell.color, from, to, cell.room * FINE, StrokeCap.Round)

private fun DrawScope.acrossCell(cell: Cell, width: Float) =
    drawLine(cell.color, cell.middle - Offset(cell.room, 0f), cell.middle + Offset(cell.room, 0f), width)

private fun DrawScope.downCell(cell: Cell, width: Float) =
    drawLine(cell.color, cell.middle - Offset(0f, cell.room), cell.middle + Offset(0f, cell.room), width)

private const val PALE = 0.18f
private const val EDGE = 0.6f
private const val EDGE_WIDTH = 1.5f
private const val ROOM_OF_WIDTH = 0.46f
private const val SMALLEST_ROOM = 4f
private const val MOST_MARKS = 4000
private const val ARM = 0.22f
private const val FINE = 0.12f
private const val HAIR = 0.07f
private const val DOT = 0.16f
private const val HALF_TURN = 180f
