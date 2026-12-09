package com.irochi.simplebookreader.engine.ink

import androidx.compose.ui.geometry.Offset

/**
 * How the line being drawn looks. [widthPx] is its width on screen under a medium press. A
 * [seeThrough] line is laid down like a highlighter, so going over the same spot twice in one
 * stroke does not darken it. With [pressure], a pen that tells how hard it presses draws thinner
 * and thicker; a finger, which cannot tell, draws one width. With [penOnly], nothing but a pen
 * draws at all.
 */
data class WetBrush(
    val argb: Int,
    val widthPx: Float,
    val seeThrough: Boolean,
    val pressure: Boolean = false,
    val penOnly: Boolean = false,
)

/**
 * A line the reader finished drawing. [spots] are the places the pen passed through, measured from
 * the surface's top left corner. [pressures] says how hard a pen pressed at each of them, from 0 to
 * 1; it is empty when the line was drawn with a finger or the brush did not ask.
 */
class DrawnStroke(val spots: List<Offset>, val pressures: List<Float>)
