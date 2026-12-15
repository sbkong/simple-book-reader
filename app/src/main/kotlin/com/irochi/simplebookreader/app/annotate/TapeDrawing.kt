package com.irochi.simplebookreader.app.annotate

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.TapePattern
import com.irochi.simplebookreader.domain.annotation.covers
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import kotlin.math.roundToInt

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
    // The pattern is one small picture laid over the page like tiles, and the band is drawn with
    // it as with a paint. So the marks stand still on the page however the tape grows, and a long
    // tape is one stroke to draw, not thousands of marks cut to its shape.
    val print = band.stroke.pattern?.let { printOf(it, Printing(band.width, strength)) }
    if (print != null) drawPath(line, print, style = whole)
    if (!band.stroke.covers) {
        drawPath(outlineOf(line, band.width), ground.copy(alpha = EDGE), style = StrokeStyle(EDGE_WIDTH))
    }
}

/** The shape a broad line fills, for the fine edge of a tape that has been turned over. */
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
internal data class Printing(val width: Float, val strength: Float) {
    /** The room one mark has, in whole pixels, so that the tiles meet without a seam. */
    val room: Int get() = (width * ROOM_OF_WIDTH).coerceAtLeast(SMALLEST_ROOM).roundToInt()
}

/** One place a pattern puts a mark: its middle, the room it has, and whether it is in an odd row. */
internal class Cell(val middle: Offset, val room: Float, val odd: Boolean, val color: Color)

/** The paints already made, by pattern, room and strength: a few are in use at a time. */
private val PRINTS = object : LinkedHashMap<Triple<TapePattern, Int, Float>, Brush>() {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Triple<TapePattern, Int, Float>, Brush>) =
        size > PRINTS_KEPT
}

/** The paint that prints [pattern]: one tile of it, repeated over the whole page from the page's corner. */
private fun printOf(pattern: TapePattern, printing: Printing): Brush =
    PRINTS.getOrPut(Triple(pattern, printing.room, printing.strength)) {
        ShaderBrush(ImageShader(tileOf(pattern, printing), TileMode.Repeated, TileMode.Repeated))
    }

/**
 * One tile of a pattern: a mark's room across and two rooms down, since every other row is
 * shifted by half a step. The marks of the cells around are drawn too, so that a mark cut by the
 * tile's edge goes on in the next tile.
 */
internal fun tileOf(pattern: TapePattern, printing: Printing): ImageBitmap {
    val room = printing.room
    val tile = Bitmap.createBitmap(room, room * ROWS_IN_A_TILE, Bitmap.Config.ARGB_8888).asImageBitmap()
    val color = Color(pattern.marks).copy(alpha = printing.strength)
    val all = Size(tile.width.toFloat(), tile.height.toFloat())
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(tile), all) {
        for (row in -1..ROWS_IN_A_TILE + 1) {
            for (column in -1..2) {
                val odd = row.mod(2) == 1
                val shift = if (odd) room / 2f else 0f
                // Half a pixel in, so that a hairline fills one row of pixels and does not smear over two.
                val middle = Offset(column * room + shift + HALF_PIXEL, row * room + HALF_PIXEL)
                MARKS.getValue(pattern)(this, Cell(middle, room.toFloat(), odd, color))
            }
        }
    }
    return tile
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

/** A line across the cell and its neighbours, never thinner than a pixel. */
private fun DrawScope.acrossCell(cell: Cell, width: Float) {
    val reach = Offset(cell.room, 0f)
    drawLine(cell.color, cell.middle - reach, cell.middle + reach, width.coerceAtLeast(1f))
}

/** A line down the cell and its neighbours, never thinner than a pixel. */
private fun DrawScope.downCell(cell: Cell, width: Float) {
    val reach = Offset(0f, cell.room)
    drawLine(cell.color, cell.middle - reach, cell.middle + reach, width.coerceAtLeast(1f))
}

private const val PALE = 0.18f
private const val EDGE = 0.6f
private const val EDGE_WIDTH = 1.5f
private const val ROOM_OF_WIDTH = 0.46f
private const val SMALLEST_ROOM = 4f
private const val ROWS_IN_A_TILE = 2
private const val HALF_PIXEL = 0.5f
private const val PRINTS_KEPT = 12
private const val ARM = 0.22f
private const val FINE = 0.12f
private const val HAIR = 0.07f
private const val DOT = 0.16f
private const val HALF_TURN = 180f
