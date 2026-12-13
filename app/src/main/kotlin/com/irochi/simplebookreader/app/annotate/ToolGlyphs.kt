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
 */
internal enum class Glyph(val strokes: String, val mirrored: Boolean = false) {
    /** A pencil lying aslant: its barrel, the line where the wood begins, and its point in the pen's own colour. */
    PEN("P .2 .62 .64 .18 .82 .36 .38 .8 z;P .52 .3 .7 .48;G .2 .62 .38 .8 .13 .87"),
    /** A broad marker lying aslant with its chisel tip down, over a stroke of its own colour. */
    HIGHLIGHTER("P .4 .5 .66 .16 .84 .34 .58 .68 z;P .4 .5 .3 .68 .44 .78 .58 .68;A .14 .9 .86 .9 .1"),
    /** A letter with a band of the highlighter's colour laid across it. */
    TEXT_HIGHLIGHTER("A .14 .56 .86 .56 .32;L .28 .22 .72 .22 .08;L .5 .22 .5 .8 .08"),
    /** A block eraser lying aslant, its sleeve marked off, on the line it rubs along. */
    ERASER("P .6 .12 .88 .4 .46 .82 .18 .54 z;P .4 .32 .68 .6;L .46 .86 .88 .86 .07"),
    /** A lasso: a loop in dashes with its loose end. */
    SELECT("O .12 .14 .76 .56;B .3 .66 .2 .76 .26 .9 .44 .86"),
    /** A strip of tape in its own colour, torn at both ends. */
    TAPE(
        "F .14 .36 .72 .28;L .16 .34 .84 .34 .05;L .16 .66 .84 .66 .05;" +
            "P .14 .32 .2 .41 .14 .5 .2 .59 .14 .68;P .86 .32 .8 .41 .86 .5 .8 .59 .86 .68",
    ),
    STYLE("L .25 .7 .5 .15 .08;L .5 .15 .75 .7 .08;L .35 .5 .65 .5 .08;A .2 .88 .8 .88 .12"),
    NOTE("P .2 .2 .8 .2 .8 .6 .6 .8 .2 .8 z;P .6 .8 .6 .6 .8 .6"),
    SHAPES("C .36 .38 .22;R .42 .46 .4 .38"),
    UNDO(TURN_BACK),

    /** Undo's arrow, turned the other way. */
    REDO(TURN_BACK, mirrored = true),
    /** Three lines, each thicker than the last. */
    SIZE("L .2 .24 .8 .24 .04;L .2 .48 .8 .48 .1;L .22 .76 .78 .76 .2"),
    LOOP("O .12 .2 .76 .6"),
    CLOSE("L .22 .22 .78 .78 .09;L .78 .22 .22 .78 .09"),
    MINUS("L .12 .5 .88 .5 .07"),
    PLUS("L .12 .5 .88 .5 .07;L .5 .12 .5 .88 .07"),
    STAR(STAR_OUTLINE),

    /** A pen's nib with a small star beside it: the pens the reader kept. */
    KEPT_PENS("P .1 .78 .16 .5 .52 .14 .78 .4 .42 .76 z;P .1 .78 .3 .58;" + SMALL_STAR),

    /** Two arrows that meet: making a panel small. */
    SHRINK("P .6 .12 .6 .4 .88 .4;L .6 .4 .9 .1 .07;P .4 .88 .4 .6 .12 .6;L .4 .6 .1 .9 .07"),

    /** An arrowhead pointing up: folding a list away. */
    FOLD("P .22 .62 .5 .36 .78 .62"),
    CLOCK("C .5 .5 .4;P .5 .26 .5 .52 .68 .6"),

    /** A book lying open: its two pages, and the fold between them. */
    OPEN_BOOK("P .5 .3 .34 .2 .12 .22 .12 .76 .34 .74 .5 .84 .66 .74 .88 .76 .88 .22 .66 .2 z;L .5 .3 .5 .84 .07"),
    CHECK("P .24 .52 .44 .7 .78 .32"),
    BOX("P .15 .25 .85 .25 .85 .75 .15 .75 z"),
}

private const val STAR_OUTLINE =
    "P .5 .08 .62 .36 .93 .39 .7 .6 .77 .9 .5 .74 .23 .9 .3 .6 .07 .39 .38 .36 z"
private const val SMALL_STAR =
    "P .74 .56 .79 .68 .92 .69 .82 .78 .85 .91 .74 .84 .63 .91 .66 .78 .56 .69 .69 .68 z"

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
 * Draws [glyph] in [tint], or in the colour text has here. [accent] colours the part that shows
 * the tool's own colour, if it has one.
 */
@Composable
internal fun ToolGlyph(
    glyph: Glyph,
    accent: Color? = null,
    modifier: Modifier = Modifier.size(GLYPH.dp),
    tint: Color? = null,
) {
    val ink = tint ?: LocalContentColor.current
    Canvas(modifier) { glyphStrokes(glyph).forEach { draw(it, GlyphColors(ink, accent ?: ink)) } }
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
