package com.irochi.simplebookreader.engine.ink

import androidx.compose.ui.geometry.Offset

/**
 * How the line being drawn looks. [widthPx] is the width it is set to, on screen. A [seeThrough]
 * line is laid down like a highlighter, so going over the same spot twice in one stroke does not
 * darken it. With [pressure], the line is one that will be kept thinner and thicker as [swell]
 * says, by how hard the pen pressed; under the pen it is drawn as wide as a medium press keeps it.
 * With [penOnly], nothing but a pen draws at all.
 */
data class WetBrush(
    val argb: Int,
    val widthPx: Float,
    val seeThrough: Boolean,
    val pressure: Boolean = false,
    val penOnly: Boolean = false,
    val swell: WetSwell = WetSwell(),
)

/**
 * How many times its set width a pressed line is under the [lightest] touch and under the
 * [hardest] press; between the two it grows evenly with the pressure.
 */
data class WetSwell(val lightest: Float = 1f, val hardest: Float = 1f) {
    /** How many times its set width the line is under a medium press. */
    val medium: Float get() = (lightest + hardest) / 2
}

/**
 * A line the reader finished drawing. [spots] are the places the pen passed through, measured from
 * the surface's top left corner. [pressures] says how hard a pen pressed at each of them, from 0 to
 * 1; it is empty when the line was drawn with a finger or the brush did not ask.
 */
class DrawnStroke(val spots: List<Offset>, val pressures: List<Float>)
