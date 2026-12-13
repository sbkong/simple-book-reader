package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Pens

private val TWO_SPOTS = listOf(PagePoint(0f, 0f), PagePoint(1f, 1f))
private val LIGHTEST_THEN_HARDEST = listOf(0f, 1f)

/** How the pen in use swells with pressure: what its line is kept as under the lightest touch and the hardest press. */
internal fun swellOf(pens: Pens): Swell {
    val line = pens.pen(TWO_SPOTS, LIGHTEST_THEN_HARDEST)
    val (lightest, hardest) = line.widths.map { it / line.widthOfPage }
    return if (line.pressures.isEmpty()) Swell.NONE else Swell(lightest, hardest)
}

/**
 * A highlighter's colour as it is drawn under the pen. It is laid over the letters there, not
 * multiplied with them as it is once the line is kept, so it is drawn no stronger than lets the
 * letters show through while it is drawn.
 */
internal fun whileMarking(argb: Int): Int {
    val strength = minOf(argb ushr ALPHA_SHIFT, STRONGEST_UNDER_THE_PEN)
    return (strength shl ALPHA_SHIFT) or (argb and RGB)
}

private const val ALPHA_SHIFT = 24
private const val RGB = 0x00FFFFFF
private const val STRONGEST_UNDER_THE_PEN = 0x80
