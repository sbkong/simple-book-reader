package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import com.irochi.simplebookreader.domain.annotation.PenKind

/**
 * The picture of a pen standing with its tip up, in a space [PEN_ACROSS] wide and [PEN_TALL] tall.
 * It is written down as parts, drawn in order, each a letter for what the part is made of and the
 * outline of the part as an SVG path:
 *
 *     m   metal: a nib, or the cone of a ballpoint
 *     d   dark: a collar, or the neck of a highlighter
 *     c   the pen's own colour
 *     s   a thin line in the pen's own colour: the slit of a nib
 *     w   white
 *     o   wood
 *     f   bristles: the pen's own colour at the tip, fading out toward the handle
 *     b   the body: white, and in the pen's own colour down to as far as the pen is filled
 *     t   thin darker lines on the body, seen where it is coloured
 *
 * A pen at rest has its colour only in a band at the top of its body, down to [band]; the pen in
 * use is coloured all the way down.
 */
internal class PenArt(written: String, val band: Float) {
    val parts: List<Pair<Char, Path>> by lazy {
        written.split(";").map { part ->
            val text = part.trim()
            text.first() to PathParser().parsePathString(text.drop(1)).toPath()
        }
    }
}

/** How a pen is drawn just now: in its colour, and [filled] from 0, at rest, to 1, in use. */
internal class PenInks(val color: Color, val filled: Float, val band: Float)

/** Draws [art] at the top left of the space, as wide as the space is. */
internal fun DrawScope.drawPen(art: PenArt, color: Color, filled: Float) {
    val inks = PenInks(color.copy(alpha = 1f), filled, art.band)
    scale(size.width / PEN_ACROSS, pivot = Offset.Zero) {
        art.parts.forEach { (made, outline) -> (MADE_OF[made] ?: PLAIN)(this, outline, inks) }
    }
}

private val PLAIN: DrawScope.(Path, PenInks) -> Unit = { outline, inks -> drawPath(outline, rounded(inks.color)) }

/** How each kind of part is drawn. */
private val MADE_OF: Map<Char, DrawScope.(Path, PenInks) -> Unit> = mapOf(
    'm' to { outline, _ -> drawPath(outline, Brush.horizontalGradient(METAL, LEFT, RIGHT)) },
    'd' to { outline, _ -> drawPath(outline, rounded(DARK)) },
    'w' to { outline, _ -> drawPath(outline, rounded(WHITE)) },
    'o' to { outline, _ -> drawPath(outline, rounded(WOOD)) },
    's' to { outline, inks -> drawPath(outline, inks.color, style = Stroke(SLIT, cap = StrokeCap.Round)) },
    'f' to { outline, inks ->
        drawPath(outline, Brush.verticalGradient(BRISTLES to inks.color, 1f to WHITE, endY = BRISTLES_END))
    },
    'b' to { outline, inks ->
        drawPath(outline, rounded(WHITE))
        clipRect(bottom = inks.coloured) { drawPath(outline, rounded(inks.color)) }
    },
    't' to { outline, inks ->
        clipRect(bottom = inks.coloured) { drawPath(outline, shade(inks.color, DEEP), style = Stroke(TICK)) }
    },
)

/** How far down the body is in the pen's own colour. */
private val PenInks.coloured: Float get() = band + (PEN_TALL - band) * filled

/** [color] across a round barrel: darker toward the sides, with a lighter streak left of the middle. */
private fun rounded(color: Color): Brush = Brush.horizontalGradient(
    0f to shade(color, DEEP),
    LIT_FROM to color,
    LIT to lerp(color, Color.White, GLINT),
    LIT_TO to color,
    1f to shade(color, DEEP),
    startX = LEFT,
    endX = RIGHT,
)

private fun shade(color: Color, by: Float): Color = lerp(color, Color.Black, by)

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

private const val NIB_HOLE = "c M36 38 h5 v13 a2.5 2.5 0 0 1 -5 0 Z"

private val FOUNTAIN_PEN = PenArt(
    "m M38.5 0 C40 14 58 36 58 54 C58 68 50 74 48 82 L29 82 C27 74 19 68 19 54 C19 36 37 14 38.5 0 Z;" +
        "s M38.5 3 L38.5 38;$NIB_HOLE;d M25 82 h27 v6 h-27 Z;b M21 88 h35 l3 80 h-41 Z;" +
        "t M21 104 h10 M20 116 h37 M20 128 h10 M20 140 h10 M19 152 h10",
    band = 113f,
)

private val CALLIGRAPHY_PEN = PenArt(
    "m M36 0 h5 l3 22 l13 10 l-4 50 h-29 l-4 -50 l13 -10 Z;s M38.5 3 L38.5 38;$NIB_HOLE;" +
        "d M24 82 h29 v7 h-29 Z;b M22 89 h33 l3 79 h-39 Z",
    band = 114f,
)

private val BALL_PEN = PenArt(
    "c M38.5 3 l3 9 h-6 Z;m M35.5 12 h6 l4 12 h-14 Z;" +
        "w M31.5 24 h14 C50 40 57 60 57 74 L57 88 H20 L20 74 C20 60 27 40 31.5 24 Z;b M18 88 h41 v80 h-41 Z",
    band = 116f,
)

private val PENCIL = PenArt(
    "b M17 70 h43 v98 h-43 Z;c M38.5 0 L47 24 H30 Z;" +
        "o M30 24 H47 L60 76 q-5.4 -7 -10.75 0 q-5.4 -7 -10.75 0 q-5.4 -7 -10.75 0 q-5.4 -7 -10.75 0 Z",
    band = 104f,
)

private val BRUSH = PenArt(
    "f M38.5 0 C46 12 57 34 57 52 C57 66 52 76 51 86 H26 C25 76 20 66 20 52 C20 34 31 12 38.5 0 Z;" +
        "b M25 86 h27 C54 100 59 120 59 168 H18 C18 120 23 100 25 86 Z",
    band = 112f,
)

private const val MARKER_BELOW = "d M29 22 h19 l8 34 v20 h-35 v-20 Z;b M21 76 h35 v92 h-35 Z"
private const val MARKER_BAND = 100f
private val CHISEL_MARKER = PenArt("c M31 6 L46 0 V22 H31 Z;$MARKER_BELOW", MARKER_BAND)
private val ROUND_MARKER = PenArt("c M33 22 V8 a5.5 5.5 0 0 1 11 0 V22 Z;$MARKER_BELOW", MARKER_BAND)

internal const val PEN_ACROSS = 77f
internal const val PEN_TALL = 168f

/** A barrel's sides, between which its roundness is shaded. */
private const val LEFT = 18f
private const val RIGHT = 59f
private const val LIT_FROM = 0.22f
private const val LIT = 0.36f
private const val LIT_TO = 0.62f
private const val GLINT = 0.18f
private const val DEEP = 0.2f
private const val SLIT = 2f
private const val TICK = 1.6f
private const val BRISTLES = 0.15f
private const val BRISTLES_END = 80f
private const val METAL_SHADE = 0xFFBDBDC2
private const val METAL_SHINE = 0xFFF3F3F5
private const val METAL_FAR = 0xFFD2D2D6
private const val DARK_ARGB = 0xFF45454A
private const val WHITE_ARGB = 0xFFF6F6F8
private const val WOOD_ARGB = 0xFFE6D3B8
private val METAL = listOf(Color(METAL_SHADE), Color(METAL_SHINE), Color(METAL_FAR))
private val DARK = Color(DARK_ARGB)
private val WHITE = Color(WHITE_ARGB)
private val WOOD = Color(WOOD_ARGB)
