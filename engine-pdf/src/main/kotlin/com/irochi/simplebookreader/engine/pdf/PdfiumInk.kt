package com.irochi.simplebookreader.engine.pdf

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
                line.color.argb,
                line.widths.first(),
                line.widths.takeIf { line.variesInWidth }?.toFloatArray(),
            )
        }
    }.all { it }
}

/** The whole lines a pen line is written as: itself, or each dash or dot of it. */
private fun PdfiumDocument.wholeLines(ink: PageAnnotation.Ink): List<Stroke> {
    val stroke = ink.stroke
    if (stroke.dash == null) return listOf(stroke)
    val size = pageSize(ink.page)
    return stroke.pieces(size.width / size.height).filter { it.size > 1 }.map { stroke.copy(points = it, dash = null) }
}
