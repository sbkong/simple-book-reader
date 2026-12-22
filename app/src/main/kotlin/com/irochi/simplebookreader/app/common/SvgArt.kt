package com.irochi.simplebookreader.app.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.PathParser
import java.util.concurrent.ConcurrentHashMap

/**
 * A picture kept as an SVG file among the app's resources, in the folder `art`: an icon, a tool's
 * picture, a pen standing in its panel. To change a picture, change its file. It is [wide] and
 * [tall] in the units its parts are written in. [ink] is the colour the file says its example is
 * drawn in, for a picture that is drawn in a colour chosen later.
 *
 * Of SVG, what the pictures need is read: paths, lines, rectangles, circles and lines through
 * points; groups that turn, move and scale; fills and outlines in one colour or a gradient along a
 * line. Shadows are left out. Anything else in a file is an error, so that a picture is never
 * drawn wrong without a word.
 */
internal class SvgArt(val wide: Float, val tall: Float, val parts: List<SvgPart>, val ink: Color?) {
    companion object {
        private val read = ConcurrentHashMap<String, SvgArt>()

        /** The picture in the file [name], which is given without its ending. It is read once. */
        fun named(name: String): SvgArt = read.getOrPut(name) {
            val file = SvgArt::class.java.getResourceAsStream("/art/$name.svg")
            requireNotNull(file) { "No picture is named $name" }.use { readSvg(name, it) }
        }
    }
}

/** One shape of a picture: its [outline] as a path is written, how it is turned, and how it is painted. */
internal class SvgPart(val outline: String, val turns: List<SvgTurn>, val look: SvgLook) {
    val path: Path by lazy {
        PathParser().parsePathString(outline).toPath().apply { if (look.evenOdd) fillType = PathFillType.EvenOdd }
    }
    val turned: Matrix by lazy { Matrix().apply { turns.forEach { it.turn(this) } } }
}

/** How a shape is painted: what fills it and what its outline is drawn in, each as faint as it says. */
internal class SvgLook(
    val fill: SvgPaint?,
    val fillFaint: Float,
    val stroke: SvgPaint?,
    val strokeFaint: Float,
    val line: SvgLine,
    val evenOdd: Boolean,
)

/** An outline: how thick, how it ends and turns corners, and its dashes if it has any. */
internal class SvgLine(
    val wide: Float,
    val cap: StrokeCap,
    val join: StrokeJoin,
    val miter: Float,
    val dashes: List<Float>,
) {
    val style: Stroke
        get() {
            val dashed = dashes.takeIf { it.size > 1 }?.let { PathEffect.dashPathEffect(it.toFloatArray()) }
            return Stroke(wide, miter, cap, join, dashed)
        }
}

internal sealed interface SvgPaint {
    class Plain(val color: Color) : SvgPaint

    /**
     * Colours changing along the line [from] one point [to] another. [boxed], the points are
     * parts of the shape's own width and height; otherwise they are in the picture's units.
     */
    class Graded(val from: Offset, val to: Offset, val boxed: Boolean, val stops: List<Pair<Float, Color>>) : SvgPaint
}

/** What a group does to everything in it. */
internal sealed interface SvgTurn {
    class Rotate(val degrees: Float, val about: Offset) : SvgTurn

    class Move(val by: Offset) : SvgTurn

    class Scale(val across: Float, val down: Float) : SvgTurn
}

private fun SvgTurn.turn(matrix: Matrix) = when (this) {
    is SvgTurn.Rotate -> {
        matrix.translate(about.x, about.y)
        matrix.rotateZ(degrees)
        matrix.translate(-about.x, -about.y)
    }
    is SvgTurn.Move -> matrix.translate(by.x, by.y)
    is SvgTurn.Scale -> matrix.scale(across, down)
}
