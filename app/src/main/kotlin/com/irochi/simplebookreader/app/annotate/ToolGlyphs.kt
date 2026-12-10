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
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.annotation.PenKind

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
 *     G x y x y ...       a shape filled with the tool's own colour
 *     S x y x y ...       a shape filled softly, as a pen's barrel is
 *
 * The pictures of the pens are two units tall and stand with their tips up.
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
    SIZE("L .15 .5 .85 .5 .14"),
    LOOP("O .12 .2 .76 .6"),
    BOX("P .15 .25 .85 .25 .85 .75 .15 .75 z"),
    FOUNTAIN_PEN(BARREL + ";S .5 .2 .7 1 .3 1;A .5 .2 .5 .45 .07;L .5 .5 .5 .85 .04"),
    CALLIGRAPHY_PEN(BARREL + ";S .34 .3 .66 .3 .7 1 .3 1;A .34 .3 .66 .3 .08"),
    BALL_PEN(BARREL + ";S .5 .32 .7 1 .3 1;A .5 .3 .5 .42 .1"),
    PENCIL("G .3 1 .7 1 .7 2 .3 2;S .5 .4 .7 1 .3 1;G .5 .3 .58 .52 .42 .52"),
    BRUSH("S .34 .9 .66 .9 .7 2 .3 2;G .5 .15 .66 .7 .6 .9 .4 .9 .34 .7"),
    CHISEL_MARKER("S .28 .9 .72 .9 .72 2 .28 2;G .36 .25 .64 .42 .64 .9 .36 .9"),
    ROUND_MARKER("S .28 .9 .72 .9 .72 2 .28 2;G .4 .38 .6 .38 .64 .9 .36 .9;A .5 .32 .5 .4 .2"),
}

/** A pen's barrel, soft above and in the pen's own colour below. */
private const val BARREL = "S .3 1 .7 1 .7 2 .3 2;G .3 1.3 .7 1.3 .7 2 .3 2"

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
internal fun ToolGlyph(glyph: Glyph, accent: Color? = null, modifier: Modifier = Modifier.size(GLYPH.dp)) {
    val ink = LocalContentColor.current
    Canvas(modifier) { glyphStrokes(glyph).forEach { draw(it, GlyphColors(ink, accent ?: ink)) } }
}

/** The picture of each kind of pen and highlighter. */
internal val PenKind.picture: Glyph
    get() = when (this) {
        PenKind.CALLIGRAPHY -> Glyph.CALLIGRAPHY_PEN
        PenKind.BALLPOINT -> Glyph.BALL_PEN
        PenKind.PENCIL -> Glyph.PENCIL
        PenKind.BRUSH -> Glyph.BRUSH
        PenKind.HIGHLIGHTER -> Glyph.CHISEL_MARKER
        PenKind.MARKER -> Glyph.ROUND_MARKER
        PenKind.PEN, PenKind.TAPE -> Glyph.FOUNTAIN_PEN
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
    val drawn = Drawn(stroke, stroke.numbers.map { it * unit }, colors, unit)
    (KINDS[stroke.kind] ?: OUTLINE)(this, drawn)
}

/** A stroke ready to be drawn: its numbers in pixels, the colours, and how many pixels a unit is. */
private class Drawn(val stroke: GlyphStroke, val n: List<Float>, val colors: GlyphColors, val unit: Float) {
    val thin get() = StrokeStyle(LINE * unit, cap = StrokeCap.Round)
    val from get() = Offset(n[0], n[1])
    val room get() = Size(n[2], n[THIRD])
}

/** A line through the stroke's points, drawn as an outline; what any kind not named below is. */
private val OUTLINE: DrawScope.(Drawn) -> Unit =
    { drawPath(pathThrough(it.stroke, it.n), it.colors.ink, style = it.thin) }

/** How each kind of stroke is drawn. */
private val KINDS: Map<Char, DrawScope.(Drawn) -> Unit> = mapOf(
    'L' to { drawLine(it.colors.ink, it.from, Offset(it.n[2], it.n[THIRD]), it.n[FOURTH], StrokeCap.Round) },
    'A' to { drawLine(it.colors.accent, it.from, Offset(it.n[2], it.n[THIRD]), it.n[FOURTH], StrokeCap.Round) },
    'R' to { drawRect(it.colors.ink, it.from, it.room, style = it.thin) },
    'F' to { drawRect(it.colors.accent, it.from, it.room) },
    'C' to { drawCircle(it.colors.ink, it.n[2], it.from, style = it.thin) },
    'O' to { drawOval(it.colors.ink, it.from, it.room, style = dashes(it.unit)) },
    'G' to { drawPath(pathThrough(it.stroke, it.n), it.colors.accent) },
    'S' to { drawPath(pathThrough(it.stroke, it.n), it.colors.ink.copy(alpha = SOFT)) },
)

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
private const val POINTS_ONLY = "PBGS"
private const val SOFT = 0.22f
private const val LINE = 0.08f
private const val DASH = 0.12f
private const val GAP = 0.1f
private const val THIRD = 3
private const val FOURTH = 4
private const val FIFTH = 5
private const val SIXTH = 6
private const val SEVENTH = 7
