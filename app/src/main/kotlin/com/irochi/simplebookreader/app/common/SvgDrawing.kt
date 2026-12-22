package com.irochi.simplebookreader.app.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import kotlin.math.min

/**
 * Draws [art] as large as it fits in what is drawn on, in the middle of it. [inked] says what each
 * colour written in the file is drawn as; unless it is given, as the file has it.
 */
internal fun DrawScope.drawArt(art: SvgArt, inked: (Color) -> Color = { it }) {
    val fit = min(size.width / art.wide, size.height / art.tall)
    val left = (size.width - art.wide * fit) / 2
    val top = (size.height - art.tall * fit) / 2
    withTransform({
        translate(left, top)
        scale(fit, fit, Offset.Zero)
    }) { drawParts(art, inked) }
}

/** Draws the shapes of [art] from the top left, a unit of the picture to a pixel. */
internal fun DrawScope.drawParts(art: SvgArt, inked: (Color) -> Color) = art.parts.forEach { part ->
    withTransform({ transform(part.turned) }) {
        val look = part.look
        look.fill?.let { drawPath(part.path, part.brush(it, inked), look.fillFaint) }
        look.stroke?.let { drawPath(part.path, part.brush(it, inked), look.strokeFaint, look.line.style) }
    }
}

/** What [paint] paints this shape with, each of its colours as [inked] has it. */
internal fun SvgPart.brush(paint: SvgPaint, inked: (Color) -> Color): Brush = when (paint) {
    is SvgPaint.Plain -> SolidColor(inked(paint.color))
    is SvgPaint.Graded -> {
        val room = if (paint.boxed) path.getBounds() else UNITS
        val colors = paint.stops.map { inked(it.second) }
        ShaderBrush(LinearGradientShader(room.at(paint.from), room.at(paint.to), colors, paint.stops.map { it.first }))
    }
}

/** The point that lies [part] of the way across and down this room. */
private fun Rect.at(part: Offset) = Offset(left + part.x * width, top + part.y * height)

private val UNITS = Rect(0f, 0f, 1f, 1f)
