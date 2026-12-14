package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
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
 * Whether the low-latency surface draws the pen in use as its line will be kept: one width or
 * swelling with pressure, and unbroken. It cannot make a broad nib's line, which is wide by the
 * way it goes, nor a line of dashes or dots.
 */
internal fun drawnAsKeptBySurface(pens: Pens): Boolean {
    val line = pens.pen(TWO_SPOTS)
    return line.kind != PenKind.CALLIGRAPHY && line.dash == null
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
