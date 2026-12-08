package com.irochi.simplebookreader.engine.ink

/**
 * How the line being drawn looks. [widthPx] is its width on screen. A [seeThrough] line is laid
 * down like a highlighter, so going over the same spot twice in one stroke does not darken it.
 */
data class WetBrush(val argb: Int, val widthPx: Float, val seeThrough: Boolean)
