package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle

/**
 * The small pictures on the tool box's buttons. Each is written down as a few strokes in a square
 * one unit wide, so it is drawn at whatever size the button gives it:
 *
 *     L x1 y1 x2 y2 w     a line, w thick
 *     A x1 y1 x2 y2 w     the same in the tool's own colour
 *     P x y x y ... [z]   a line through the points, closed with z
 *     B x y x y x y x y   a curve from the first point to the last, bent toward the two between
 *     R x y w h           the outline of a rectangle
 *     F x y w h           a rectangle filled with the tool's own colour
 *     C x y r             a circle
 *     O x y w h           an oval in dashes
 */
internal enum class Glyph(val strokes: String, val mirrored: Boolean = false) {
    PEN("L .2 .8 .75 .25 .14;A .14 .86 .2 .8 .08"),
    HIGHLIGHTER("L .3 .62 .7 .22 .24;A .15 .88 .85 .88 .12"),
    TEXT_HIGHLIGHTER("A .15 .62 .85 .62 .3;L .28 .2 .72 .2 .08;L .5 .2 .5 .8 .08"),
    ERASER("P .84 .39 .61 .16 .16 .61 .39 .84 z;L .345 .43 .57 .655 .08"),
    SELECT("O .12 .2 .76 .6"),
    TAPE("F .1 .36 .8 .28;L .1 .36 .1 .64 .08;L .9 .36 .9 .64 .08"),
    STYLE("L .25 .7 .5 .15 .08;L .5 .15 .75 .7 .08;L .35 .5 .65 .5 .08;A .2 .88 .8 .88 .12"),
    NOTE("P .2 .2 .8 .2 .8 .6 .6 .8 .2 .8 z;P .6 .8 .6 .6 .8 .6"),
    SHAPES("C .36 .38 .22;R .42 .46 .4 .38"),
    UNDO(TURN_BACK),

    /** Undo's arrow, turned the other way. */
    REDO(TURN_BACK, mirrored = true),
}

/** An arrow that turns back on itself. */
private const val TURN_BACK = "B .8 .75 .8 .35 .5 .35 .22 .4;P .4 .2 .2 .4 .4 .6"

internal val Tool.glyph: Glyph
    get() = when (this) {
        Tool.HIGHLIGHTER -> Glyph.HIGHLIGHTER
        Tool.TEXT_HIGHLIGHTER -> Glyph.TEXT_HIGHLIGHTER
        Tool.ERASER -> Glyph.ERASER
        Tool.SELECT -> Glyph.SELECT
        Tool.TAPE -> Glyph.TAPE
        Tool.STYLE -> Glyph.STYLE
        Tool.NOTE -> Glyph.NOTE
        Tool.PEN, Tool.NONE -> Glyph.PEN
    }

/**
 * Draws [glyph] in the colour text has here. [accent] colours the part that shows the tool's own
 * colour, if it has one.
 */
@Composable
internal fun ToolGlyph(glyph: Glyph, accent: Color? = null) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(GLYPH.dp)) { glyphStrokes(glyph).forEach { draw(it, GlyphColors(ink, accent ?: ink)) } }
}

/** One stroke of a picture: its kind and its numbers, already turned the other way if the picture is mirrored. */
internal class GlyphStroke(val kind: Char, val numbers: List<Float>, val closed: Boolean)

internal class GlyphColors(val ink: Color, val accent: Color)

/** The strokes [glyph] is drawn with. In a mirrored picture every distance across is measured from the right. */
internal fun glyphStrokes(glyph: Glyph): List<GlyphStroke> = glyph.strokes.split(";").map { written ->
    val words = written.trim().split(" ")
    val kind = words.first().single()
    val numbers = words.drop(1).filter { it != CLOSED }.map { it.toFloat() }
    val placed = if (glyph.mirrored && kind in POINTS_ONLY) numbers.mapIndexed(::mirroredAcross) else numbers
    GlyphStroke(kind, placed, closed = words.last() == CLOSED)
}

/** Among numbers that are all points, every even one is a distance across. */
private fun mirroredAcross(index: Int, number: Float): Float = if (index % 2 == 0) 1f - number else number

private fun DrawScope.draw(stroke: GlyphStroke, colors: GlyphColors) {
    val unit = size.width
    val n = stroke.numbers.map { it * unit }
    val thin = StrokeStyle(LINE * unit, cap = StrokeCap.Round)
    when (stroke.kind) {
        'L' -> drawLine(colors.ink, Offset(n[0], n[1]), Offset(n[2], n[THIRD]), n[FOURTH], StrokeCap.Round)
        'A' -> drawLine(colors.accent, Offset(n[0], n[1]), Offset(n[2], n[THIRD]), n[FOURTH], StrokeCap.Round)
        'R' -> drawRect(colors.ink, Offset(n[0], n[1]), Size(n[2], n[THIRD]), style = thin)
        'F' -> drawRect(colors.accent, Offset(n[0], n[1]), Size(n[2], n[THIRD]))
        'C' -> drawCircle(colors.ink, n[2], Offset(n[0], n[1]), style = thin)
        'O' -> drawOval(colors.ink, Offset(n[0], n[1]), Size(n[2], n[THIRD]), style = dashes(unit))
        else -> drawPath(pathThrough(stroke, n), colors.ink, style = thin)
    }
}

private fun dashes(unit: Float) =
    StrokeStyle(LINE * unit, pathEffect = PathEffect.dashPathEffect(floatArrayOf(DASH * unit, GAP * unit)))

/** The line through a stroke's points: straight from each to the next, or one curve when the stroke is a curve. */
private fun pathThrough(stroke: GlyphStroke, n: List<Float>): Path = Path().apply {
    moveTo(n[0], n[1])
    if (stroke.kind == 'B') {
        cubicTo(n[2], n[THIRD], n[FOURTH], n[FIFTH], n[SIXTH], n[SEVENTH])
    } else {
        n.drop(2).chunked(2).forEach { (x, y) -> lineTo(x, y) }
    }
    if (stroke.closed) close()
}

internal const val GLYPH = 24
private const val CLOSED = "z"

/** The kinds of stroke whose numbers are all points, so that mirroring them is turning each point over. */
private const val POINTS_ONLY = "PB"
private const val LINE = 0.08f
private const val DASH = 0.12f
private const val GAP = 0.1f
private const val THIRD = 3
private const val FOURTH = 4
private const val FIFTH = 5
private const val SIXTH = 6
private const val SEVENTH = 7
