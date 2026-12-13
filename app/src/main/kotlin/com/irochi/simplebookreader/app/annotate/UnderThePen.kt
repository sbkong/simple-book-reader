package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.reading.Paper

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
internal fun whileMarking(argb: Int, paper: Paper = Paper.LIGHT): Int {
    val marked = if (paper == Paper.DARK) onDarkPaperMark(argb) else argb
    val strength = minOf(marked ushr ALPHA_SHIFT, STRONGEST_UNDER_THE_PEN)
    return (strength shl ALPHA_SHIFT) or (argb and RGB)
}

/**
 * The annotations as they are drawn on [paper]. On dark paper a highlighter's faint colour comes
 * out nearly as dark as the paper itself, so there what marks is drawn more strongly; the letters
 * show through it all the same.
 */
internal fun asMarkedOn(paper: Paper, annotations: List<PageAnnotation>): List<PageAnnotation> =
    if (paper != Paper.DARK) annotations else annotations.map(::markedMoreStrongly)

private fun markedMoreStrongly(annotation: PageAnnotation): PageAnnotation = when (annotation) {
    is PageAnnotation.Ink -> if (annotation.seeThrough) strongly(annotation) else annotation
    is PageAnnotation.Highlight -> annotation.copy(color = InkColor(onDarkPaperMark(annotation.color.argb)))
    is PageAnnotation.Note -> annotation
}

private fun strongly(line: PageAnnotation.Ink): PageAnnotation.Ink =
    line.copy(stroke = line.stroke.copy(color = InkColor(onDarkPaperMark(line.stroke.color.argb))))

/** A highlighter's colour as it marks dark paper: two and a half times as strong, and no stronger than full. */
internal fun onDarkPaperMark(argb: Int): Int {
    val strength = minOf((argb ushr ALPHA_SHIFT) * STRONGER_ON_DARK / HALVES, OPAQUE)
    return (strength shl ALPHA_SHIFT) or (argb and RGB)
}

private const val STRONGER_ON_DARK = 5
private const val HALVES = 2
private const val OPAQUE = 0xFF
private const val ALPHA_SHIFT = 24
private const val RGB = 0x00FFFFFF
private const val STRONGEST_UNDER_THE_PEN = 0x80
