package com.irochi.simplebookreader.engine.pdf

import com.irochi.simplebookreader.domain.annotation.LineFamily
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.pieces

/**
 * A pen line is written as one ink annotation. A line of dashes or dots is written as one for
 * each of its pieces, since an ink annotation is a whole line to every reader of the file.
 */
internal fun PdfiumDocument.addInk(ink: PageAnnotation.Ink): Boolean {
    val page = ink.page.value
    return wholeLines(ink).map { line ->
        locked { handle ->
            PdfiumAnnotationNative.addInk(
                handle,
                page,
                line.points.flatMap { listOf(it.x, it.y) }.toFloatArray(),
                argbWritten(line),
                line.widths.first(),
                line.widths.takeIf { line.variesInWidth }?.toFloatArray(),
            )
        }
    }.all { it }
}

/**
 * The colour a line is written in. A highlighter's line is written just short of opaque even at
 * full strength: a line that is at all see-through is written with a look that multiplies with
 * the page, so that the letters under it stay dark in any reader, and is read back as a highlighter's.
 */
internal fun argbWritten(line: Stroke): Int {
    val argb = line.color.argb
    val strength = argb ushr ALPHA_SHIFT
    val marks = line.kind.family == LineFamily.MARKER
    return if (marks && strength == OPAQUE) (ALMOST_OPAQUE shl ALPHA_SHIFT) or (argb and RGB) else argb
}

private const val ALPHA_SHIFT = 24
private const val OPAQUE = 0xFF
private const val ALMOST_OPAQUE = 0xFE
private const val RGB = 0x00FFFFFF

/** The whole lines a pen line is written as: itself, or each dash or dot of it. */
private fun PdfiumDocument.wholeLines(ink: PageAnnotation.Ink): List<Stroke> {
    val stroke = ink.stroke
    if (stroke.dash == null) return listOf(stroke)
    val size = pageSize(ink.page)
    return stroke.pieces(size.width / size.height).filter { it.size > 1 }.map { stroke.copy(points = it, dash = null) }
}
