package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import com.irochi.simplebookreader.app.common.SvgArt
import com.irochi.simplebookreader.app.common.drawParts
import com.irochi.simplebookreader.domain.annotation.PenKind
import kotlin.math.abs

/**
 * The picture of a pen standing with its tip up, kept as an SVG file ([SvgArt]) in a space
 * [PEN_ACROSS] wide. The file is drawn in an example ink and says which in `data-ink` on its first
 * line; whatever in it is that colour, or that colour made darker or lighter, is drawn in the
 * pen's own colour made darker or lighter by as much. Everything else is drawn as the file has it.
 *
 * A pen at rest has its colour only down to [band], and is white below; the pen in use is
 * coloured all the way down.
 */
internal class PenArt(private val file: String, val band: Float) {
    val drawn: SvgArt by lazy { SvgArt.named(file) }
    val example: Color get() = drawn.ink ?: error("$file does not say its ink in data-ink")
}

/**
 * Draws [art] at the top left of the space, as wide as the space is: in [color], and [filled] from
 * 0, at rest, to 1, in use.
 */
internal fun DrawScope.drawPen(art: PenArt, color: Color, filled: Float) {
    val coloured = art.band + (art.drawn.tall - art.band) * filled
    scale(size.width / art.drawn.wide, pivot = Offset.Zero) {
        clipRect(top = coloured, bottom = art.drawn.tall) { drawParts(art.drawn, inkedLike(art.example, WHITE)) }
        clipRect(bottom = coloured) { drawParts(art.drawn, inkedLike(art.example, color.copy(alpha = 1f))) }
    }
}

/**
 * What each colour of a picture drawn in the ink [example] is in the ink [ink]: the example's own
 * colour and its darker and lighter shades become the same shades of [ink], and any other colour
 * stays as it is.
 */
internal fun inkedLike(example: Color, ink: Color): (Color) -> Color = { written ->
    val darker = shadeToward(Color.Black, example, written)
    val lighter = shadeToward(Color.White, example, written)
    when {
        darker != null -> mixed(ink, Color.Black, darker)
        lighter != null -> mixed(ink, Color.White, lighter)
        else -> written
    }.copy(alpha = written.alpha)
}

/**
 * How far [found] lies from [from] on the way to [end], from 0 to 1; null when it is not on that
 * way, or so near its end that it is as good as black or white whatever the ink.
 */
private fun shadeToward(end: Color, from: Color, found: Color): Float? {
    val way = listOf(end.red - from.red, end.green - from.green, end.blue - from.blue)
    val gone = listOf(found.red - from.red, found.green - from.green, found.blue - from.blue)
    val far = (way.zip(gone) { a, b -> a * b }.sum() / way.map { it * it }.sum()).coerceIn(0f, 1f)
    val missed = way.zip(gone) { a, b -> abs(b - a * far) }.max()
    return far.takeIf { missed <= NEAR && far <= FAR }
}

/** [from] with [part] of the way to [to] gone, each of red, green and blue by itself. */
private fun mixed(from: Color, to: Color, part: Float) = Color(
    red = from.red + (to.red - from.red) * part,
    green = from.green + (to.green - from.green) * part,
    blue = from.blue + (to.blue - from.blue) * part,
)

internal val PenKind.art: PenArt
    get() = when (this) {
        PenKind.CALLIGRAPHY -> CALLIGRAPHY_PEN
        PenKind.BALLPOINT -> BALL_PEN
        PenKind.PENCIL -> PENCIL
        PenKind.BRUSH -> BRUSH
        PenKind.HIGHLIGHTER -> CHISEL_MARKER
        PenKind.MARKER -> ROUND_MARKER
        PenKind.PEN, PenKind.TAPE -> FOUNTAIN_PEN
    }

private val FOUNTAIN_PEN = PenArt("20-standing-pen-fountain", band = 106f)
private val CALLIGRAPHY_PEN = PenArt("21-standing-pen-calligraphy", band = 106f)
private val BALL_PEN = PenArt("22-standing-pen-ballpoint", band = 92f)
private val PENCIL = PenArt("23-standing-pen-pencil", band = 84f)
private val BRUSH = PenArt("24-standing-pen-brush", band = 92f)
private val CHISEL_MARKER = PenArt("25-standing-highlighter-chisel", band = 90f)
private val ROUND_MARKER = PenArt("26-standing-highlighter-marker", band = 90f)

internal const val PEN_ACROSS = 77f

/** How near a colour must lie to a shade of the example ink to be taken for one: four steps of 255. */
private const val NEAR = 0.016f
private const val FAR = 0.8f
private const val WHITE_ARGB = 0xFFF6F6F8
private val WHITE = Color(WHITE_ARGB)
