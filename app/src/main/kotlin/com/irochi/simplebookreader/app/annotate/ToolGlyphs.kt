package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.Pens
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke as StrokeStyle
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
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
 * The tools' own pictures are drawn with round-cornered outlines, which those strokes cannot
 * make. They are written as paths in a square 24 units wide, as vector pictures are:
 *
 *     V path              the outline of the path
 *     W path              the path filled with the tool's own colour
 *     D path              the outline of the path in dashes
 */
internal enum class Glyph(val strokes: String, val mirrored: Boolean = false) {
    /**
     * A ballpoint aslant: its cone, its barrel in the pen's own colour with a round end, and the
     * loop of a line it has just written.
     */
    PEN(
        "W M5.34 15.12L14.96 5.50A2.50 2.50 0 0 1 18.50 9.04L8.88 18.66z;" +
            "V M4 20L5.34 15.12L14.96 5.50A2.50 2.50 0 0 1 18.50 9.04L8.88 18.66z;V M5.34 15.12L8.88 18.66;" +
            "V M13.6 20.2c1.6.1 3.1-.7 3.4-2 .3-1.2-.9-1.8-1.6-.8-.8 1.2 0 2.9 1.5 2.8 1.2-.1 2.2-.6 3-1.2",
    ),
    /**
     * A broad marker aslant: a body with a flat end, a collar, and a chisel tip in its own colour.
     */
    HIGHLIGHTER(
        "W M6.26 14.34L2.73 17.88L7.82 19.58L9.66 17.74z;" +
            "V M6.76 11.44L13.12 5.08L18.92 10.88L12.56 17.24z;" +
            "V M7.54 12.22L5.84 13.92L10.08 18.16L11.78 16.46;V M6.26 14.34L2.73 17.88L7.82 19.58L9.66 17.74z",
    ),
    /**
     * A fountain pen aslant: its nib with shoulders, slit and breather hole, and its barrel in the pen's colour.
     */
    FOUNTAIN(
        "W M10.29 10.45L15.24 5.50A2.30 2.30 0 0 1 18.50 8.76L13.55 13.71z;" +
            "V M4 20L6.90 11.59L10.29 10.45L15.24 5.50A2.30 2.30 0 0 1 18.50 8.76L13.55 13.71L12.41 17.10z;" +
            "V M10.29 10.45L13.55 13.71;V M4.71 19.29L7.96 16.04;" +
            "V M8.53 14.06a1 1 0 1 0 1.41 1.41a1 1 0 1 0 -1.41 -1.41",
    ),
    /**
     * A pen aslant with a broad nib cut straight across, and its barrel in the pen's colour.
     */
    CALLIGRAPHY(
        "W M7.04 13.42L14.96 5.50A2.50 2.50 0 0 1 18.50 9.04L10.58 16.96z;" +
            "V M2.16 17.74L6.26 21.84L10.58 16.96L18.50 9.04A2.50 2.50 0 0 0 14.96 5.50L7.04 13.42z;" +
            "V M7.04 13.42L10.58 16.96;V M4.42 19.58L7.11 16.89",
    ),
    /**
     * A pencil aslant: its lead in its colour, its wood cut in a curve, and the band of its rubber at the flat end.
     */
    PENCIL(
        "W M4 20L4.58 17.89L6.11 19.42z;V M4 20L5.34 15.12L15.67 4.80L19.20 8.33L8.88 18.66z;" +
            "V M5.34 15.12Q8.38 15.62 8.88 18.66;V M13.40 7.06L16.94 10.60",
    ),
    /**
     * A brush aslant: its hairs full of its colour, a ferrule and a thin handle.
     */
    BRUSH(
        "W M4 20C2.59 16.32 5.13 13.78 8.03 13.85L10.15 15.97C10.22 18.87 7.68 21.41 4 20z;" +
            "V M4 20C2.59 16.32 5.13 13.78 8.03 13.85L10.15 15.97C10.22 18.87 7.68 21.41 4 20z;" +
            "V M8.03 13.85L9.59 12.29L11.71 14.41L10.15 15.97;" +
            "V M9.83 12.54L16.76 5.61A1.15 1.15 0 0 1 18.39 7.24L11.46 14.17",
    ),
    /**
     * The same marker with a round tip in its own colour.
     */
    MARKER(
        "W M6.26 14.34L4.42 16.18A2.4 2.4 0 0 0 7.82 19.58L9.66 17.74z;" +
            "V M6.76 11.44L13.12 5.08L18.92 10.88L12.56 17.24z;" +
            "V M7.54 12.22L5.84 13.92L10.08 18.16L11.78 16.46;" +
            "V M6.26 14.34L4.42 16.18A2.4 2.4 0 0 0 7.82 19.58L9.66 17.74z",
    ),
    /** A letter with a band of the highlighter's colour laid across it. */
    TEXT_HIGHLIGHTER(
        "W M4.5 9.5h15a1.5 1.5 0 0 1 1.5 1.5v4a1.5 1.5 0 0 1-1.5 1.5" +
            "h-15A1.5 1.5 0 0 1 3 15v-4a1.5 1.5 0 0 1 1.5-1.5z;V M7.5 5.5h9;V M12 5.5v13.5",
    ),
    /** A block eraser aslant with round corners, its sleeve marked off, on the line it rubs along. */
    ERASER("V M7 20.5l-3.8-3.8a2.2 2.2 0 0 1 0-3.1l9.1-9.1a2.2 2.2 0 0 1 3.1 0l5 5a2.2 2.2 0 0 1 0 3.1L12.5 20.5;" +
        "V M21 20.5H7;V M8 9l7 7"),
    /** The eraser on a line in dashes: it takes out only the part of a line it passes over. */
    ERASER_PART(
        "V M7 20.5l-3.8-3.8a2.2 2.2 0 0 1 0-3.1l9.1-9.1a2.2 2.2 0 0 1 3.1 0l5 5a2.2 2.2 0 0 1 0 3.1L12.5 20.5;" +
            "D M21.5 20.5H7;V M8 9l7 7",
    ),
    /** A round-cornered frame in dashes, and the pointer that picks out what is inside it. */
    SELECT_BOX("D M10 18H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3h8a3 3 0 0 1 3 3v3;" +
        "V M12.3 11.6l8.4 2.6-3.6 1.9-1.7 3.9z"),
    /** A round loop in dashes, and the pointer that picks out what is inside it. */
    SELECT("D M10.6 17.9a7.2 7 0 1 1 7.8-6.3;V M12.3 11.6l8.4 2.6-3.6 1.9-1.7 3.9z"),
    /** A strip of tape aslant, torn in teeth at both ends. */
    TAPE(
        "V M14.6 4.2l1.1 1.6 1.6-.1-.1 1.6 1.6.2-.3 1.5 1.3.4L9.4 19.8l-1.1-1.6-1.6.1.1-1.6-1.6-.2.3-1.5-1.3-.4z",
    ),
    STYLE("V M7 16.5L12 4.5l5 12;V M8.9 12.5h6.2;A .2 .88 .8 .88 .12"),
    /** A sheet with a few lines on it and one corner folded up. */
    NOTE("V M6.2 4h11.6A2.2 2.2 0 0 1 20 6.2V14l-6 6H6.2A2.2 2.2 0 0 1 4 17.8V6.2A2.2 2.2 0 0 1 6.2 4z;" +
        "V M14 20v-3.8A2.2 2.2 0 0 1 16.2 14H20;V M8 8.8h8;V M8 12.3h4"),
    /** A triangle, a circle and a round-cornered square. */
    SHAPES("V M8.3 3.8l4 6.7h-8z;V M8.3 13.6a3.4 3.4 0 1 0 .01 0z;$ROUND_SQUARE"),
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

/** A small square with round corners, low on the right. */
private const val ROUND_SQUARE = "V M14.9 13.6h4.2a1.3 1.3 0 0 1 1.3 1.3v4.2a1.3 1.3 0 0 1-1.3 1.3" +
    "h-4.2a1.3 1.3 0 0 1-1.3-1.3v-4.2a1.3 1.3 0 0 1 1.3-1.3z"

/** An arrow that turns back on itself. */
private const val TURN_BACK = "V M9 14L4 9l5-5;V M4 9h10.5a5.5 5.5 0 0 1 0 11H11"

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
 * The picture of [tool] in the tool box as [pens] have it set: the kind of pen or highlighter in
 * use, the eraser that takes whole lines or the one that cuts, the loop or the frame of the
 * selection tool. What the reader chose in a tool's panel is seen on the tool itself.
 */
internal fun glyphOf(tool: Tool, pens: Pens): Glyph = when (tool) {
    Tool.PEN -> PEN_GLYPHS[pens.penType] ?: Glyph.PEN
    Tool.HIGHLIGHTER -> Glyph.MARKER.takeIf { pens.markerType == PenKind.MARKER } ?: Glyph.HIGHLIGHTER
    else -> otherGlyphOf(tool, pens)
}

/** The eraser that cuts or takes whole lines, the selection tool's frame or loop; any other tool has one picture. */
private fun otherGlyphOf(tool: Tool, pens: Pens): Glyph = when {
    tool == Tool.ERASER && pens.eraserCuts -> Glyph.ERASER_PART
    tool == Tool.SELECT && pens.more.boxSelect -> Glyph.SELECT_BOX
    else -> tool.glyph
}

private val PEN_GLYPHS = mapOf(
    PenKind.PEN to Glyph.FOUNTAIN,
    PenKind.CALLIGRAPHY to Glyph.CALLIGRAPHY,
    PenKind.BALLPOINT to Glyph.PEN,
    PenKind.PENCIL to Glyph.PENCIL,
    PenKind.BRUSH to Glyph.BRUSH,
)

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
    val strokes = remember(glyph) { glyphStrokes(glyph) }
    val colors = GlyphColors(ink, accent ?: ink)
    // A mirrored picture is the same strokes seen from behind.
    Canvas(modifier) { scale(if (glyph.mirrored) -1f else 1f, 1f) { strokes.forEach { draw(it, colors) } } }
}

/** One stroke of a picture: its kind, and its numbers or, for a stroke written as a path, the path. */
internal class GlyphStroke(val kind: Char, val numbers: List<Float>, val closed: Boolean, val path: String? = null)

internal class GlyphColors(val ink: Color, val accent: Color)

/** The strokes [glyph] is drawn with. */
internal fun glyphStrokes(glyph: Glyph): List<GlyphStroke> = glyph.strokes.split(";").map { written ->
    val words = written.trim().split(" ")
    val kind = words.first().single()
    if (kind in PATHS) {
        GlyphStroke(kind, emptyList(), closed = false, path = written.trim().drop(2))
    } else {
        val numbers = words.drop(1).filter { it != CLOSED }.map { it.toFloat() }
        GlyphStroke(kind, numbers, closed = words.last() == CLOSED)
    }
}

private fun DrawScope.draw(stroke: GlyphStroke, colors: GlyphColors) {
    val unit = size.width
    if (stroke.path != null) return drawWritten(stroke.kind, stroke.path, colors)
    val drawn = Drawn(stroke, stroke.numbers.map { it * unit }, colors, unit)
    (KINDS[stroke.kind] ?: OUTLINE)(this, drawn)
}

/**
 * Draws a path written in a square [GRID] units wide: filled with the tool's colour, or as an
 * outline with round ends and corners, in dashes for [DASHED].
 */
private fun DrawScope.drawWritten(kind: Char, written: String, colors: GlyphColors) {
    val path = PathParser().parsePathString(written).toPath()
    val unit = size.width / GRID
    val dashes = PathEffect.dashPathEffect(floatArrayOf(DASH_LONG, DASH_GAP)).takeIf { kind == DASHED }
    val outline = StrokeStyle(OUTLINE_WIDE, cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = dashes)
    scale(unit, unit, pivot = Offset.Zero) {
        if (kind == FILLED) drawPath(path, colors.accent) else drawPath(path, colors.ink, style = outline)
    }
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

/** The kinds of stroke that are written as a path, and what each is. */
private const val PATHS = "VWD"
private const val FILLED = 'W'
private const val DASHED = 'D'

/** A written path's square is this many units wide, and its outline this many units thick. */
private const val GRID = 24f
private const val OUTLINE_WIDE = 2f
private const val DASH_LONG = 2.3f
private const val DASH_GAP = 2.2f
private const val CLOSED = "z"

private const val SOFT = 0.22f
private const val LINE = 0.08f
private const val DASH = 0.12f
private const val GAP = 0.1f
private const val THIRD = 3
private const val FOURTH = 4
private const val FIFTH = 5
private const val SIXTH = 6
private const val SEVENTH = 7
