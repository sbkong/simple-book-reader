package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.Pens
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.common.SvgArt
import com.irochi.simplebookreader.app.common.drawArt
import com.irochi.simplebookreader.domain.annotation.PenKind

/**
 * The small pictures on the tool box's buttons and in its panels. Each is kept as an SVG file
 * ([SvgArt]) drawn on 24 squares, and is drawn at whatever size the button gives it. What a file
 * draws in black is drawn in the colour text has; what it draws in any other colour is drawn in
 * the tool's own colour, so a pen's picture shows the colour the pen is set to.
 *
 * [takesAway], the picture has a minus at its upper right: the selection tool taking away from
 * what is picked.
 */
internal enum class Glyph(val file: String, val takesAway: Boolean = false) {
    PEN("03-pen-ballpoint"),
    HIGHLIGHTER("06-highlighter-chisel"),
    FOUNTAIN("01-pen-fountain"),
    CALLIGRAPHY("02-pen-calligraphy"),
    PENCIL("04-pen-pencil"),
    BRUSH("05-pen-brush"),
    MARKER("07-highlighter-marker"),
    TEXT_HIGHLIGHTER("08-text-highlighter"),

    /** The eraser that takes whole lines. */
    ERASER("09-eraser-stroke"),

    /** The eraser that takes what it passes over. */
    ERASER_AREA("10-eraser-area"),
    SELECT_BOX("12-select-box"),
    SELECT("11-select-free"),
    SELECT_MINUS("11-select-free", takesAway = true),
    SELECT_BOX_MINUS("12-select-box", takesAway = true),
    TAPE("13-tape-asis"),

    /** The tape on the button that lifts every tape off what it hides. */
    TAPE_HIDE("37-tape-hide-asis"),
    STYLE("14-style-change"),
    NOTE("15-note"),
    SHAPES("18-shapes-asis"),
    UNDO("17a-undo"),
    REDO("17b-redo"),
    SIZE("16-quick-size"),
    CLOSE("35a-close"),
    MINUS("35b-slider-minus"),
    PLUS("35c-slider-plus"),
    CLOCK("38a-recent-colors-clock"),
    OPEN_BOOK("30-mode-reading"),
    CHECK("19c-done-check"),
    ;

    val art: SvgArt get() = SvgArt.named(file)
}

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

/**
 * The selection tool's frame or loop, the eraser that takes lines or the one that cuts; any other
 * tool has one picture.
 */
private fun otherGlyphOf(tool: Tool, pens: Pens): Glyph = when {
    tool == Tool.SELECT && pens.more.boxSelect -> Glyph.SELECT_BOX
    tool == Tool.ERASER && pens.eraserCuts -> Glyph.ERASER_AREA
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
    val colors = GlyphColors(ink, accent ?: ink)
    Canvas(modifier) { drawGlyph(glyph, colors) }
}

/** Draws [glyph] over the whole of what is drawn on, in [colors]. */
internal fun DrawScope.drawGlyph(glyph: Glyph, colors: GlyphColors) {
    drawArt(glyph.art) { written -> if (written == Color.Black) colors.ink else colors.accent }
    if (glyph.takesAway) {
        val unit = size.minDimension / GLYPH
        drawLine(colors.ink, MINUS_FROM * unit, MINUS_TO * unit, MINUS_WIDE * unit, StrokeCap.Round)
    }
}

internal class GlyphColors(val ink: Color, val accent: Color)

internal const val GLYPH = 24

/** Where the minus of a picture that takes away lies, on the picture's 24 squares, and how thick it is. */
private const val MINUS_LEFT = 17.5f
private const val MINUS_RIGHT = 22.8f
private const val MINUS_DOWN = 2.6f
private val MINUS_FROM = Offset(MINUS_LEFT, MINUS_DOWN)
private val MINUS_TO = Offset(MINUS_RIGHT, MINUS_DOWN)
private const val MINUS_WIDE = 2f

