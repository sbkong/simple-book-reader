package com.irochi.simplebookreader.engine.pdf

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.TextRange

private const val INK = 0
private const val HIGHLIGHT = 1
private const val NOTE = 2
private const val OPAQUE = 0xFF
private const val ALPHA_SHIFT = 24
private const val BOX_EDGES = 4

/** Adds the annotation to the open document. Nothing reaches the file until [saveTo]. */
internal fun PdfiumDocument.add(annotation: PageAnnotation): Boolean = locked { handle ->
    val page = annotation.page.value
    when (annotation) {
        is PageAnnotation.Ink -> PdfiumAnnotationNative.addInk(
            handle,
            page,
            annotation.stroke.points.flatMap { listOf(it.x, it.y) }.toFloatArray(),
            annotation.stroke.color.argb,
            annotation.stroke.widthOfPage,
            annotation.stroke.widths.takeIf { annotation.stroke.pressures.isNotEmpty() }?.toFloatArray(),
        )
        is PageAnnotation.Highlight -> PdfiumAnnotationNative.addHighlight(
            handle,
            page,
            annotation.boxes.flatMap { listOf(it.left, it.top, it.right, it.bottom) }.toFloatArray(),
            annotation.color.argb,
        )
        is PageAnnotation.Note ->
            PdfiumAnnotationNative.addNote(handle, page, annotation.at.x, annotation.at.y, annotation.text)
    }
}

/** The pen lines, highlights and notes on a page, whoever made them. Other kinds of annotation are left alone. */
internal fun PdfiumDocument.annotations(page: PageIndex): List<SavedAnnotation> = locked { handle ->
    val found = mutableListOf<SavedAnnotation>()
    PdfiumAnnotationNative.list(handle, page.value) { index, kind, argb, numbers, text ->
        val geometry = numbers.drop(1)
        val read = when (kind) {
            INK -> inkFrom(page, InkColor(argb), width = numbers[0], geometry)
            HIGHLIGHT -> highlightFrom(page, InkColor(argb), geometry)
            NOTE -> PageAnnotation.Note(page, PagePoint(geometry[0], geometry[1]), text.orEmpty())
            else -> null
        }
        if (read != null) found += SavedAnnotation(index, read)
    }
    found
}

/** Hides or shows again one annotation of the open document. The file is not touched. */
internal fun PdfiumDocument.setHidden(mark: FileMark, hidden: Boolean): Boolean =
    locked { PdfiumAnnotationNative.setHidden(it, mark.page.value, mark.index, hidden) }

internal fun PdfiumDocument.remove(saved: SavedAnnotation): Boolean =
    locked { PdfiumAnnotationNative.remove(it, saved.annotation.page.value, saved.index) }

/** The boxes around the text from the character at [from] to the one at [to]; empty when either is off the text. */
internal fun PdfiumDocument.textBoxesBetween(page: PageIndex, from: PagePoint, to: PagePoint): List<ContentBounds> {
    val start = locked { PdfiumTextNative.charIndexAt(it, page.value, from.x, from.y) }
    val end = locked { PdfiumTextNative.charIndexAt(it, page.value, to.x, to.y) }
    if (start < 0 || end < 0) return emptyList()
    return textBoxes(page, TextRange(minOf(start, end), maxOf(start, end) - minOf(start, end) + 1))
}

/** Writes the whole document, with what was added to it, to a new file at [path]. */
internal fun PdfiumDocument.saveTo(path: String): Boolean = locked { PdfiumAnnotationNative.save(it, path) }

/** Writes the whole document to a new file at [path] that opens without a password. */
internal fun PdfiumDocument.saveUnprotectedTo(path: String): Boolean =
    locked { PdfiumAnnotationNative.saveUnprotected(it, path) }

/** Whether the document carries a digital signature. Writing to a signed file makes the signature invalid. */
val PdfiumDocument.isSigned: Boolean get() = locked { PdfiumNative.signatureCount(it) > 0 }

// What a file holds is not ours to trust: anything that does not make a valid annotation is skipped.

private fun inkFrom(page: PageIndex, color: InkColor, width: Float, geometry: List<Float>): PageAnnotation? {
    val points = geometry.chunked(2).map { (x, y) -> PagePoint(x, y) }
    if (points.isEmpty() || width <= 0f) return null
    val pen = if (color.argb ushr ALPHA_SHIFT == OPAQUE) PenKind.PEN else PenKind.HIGHLIGHTER
    return PageAnnotation.Ink(page, Stroke(points, color, width, pen))
}

private fun highlightFrom(page: PageIndex, color: InkColor, geometry: List<Float>): PageAnnotation? {
    val boxes = geometry.chunked(BOX_EDGES)
        .filter { it[0] < it[2] && it[1] < it[BOX_EDGES - 1] }
        .map { ContentBounds(it[0], it[1], it[2], it[BOX_EDGES - 1]) }
    return if (boxes.isEmpty()) null else PageAnnotation.Highlight(page, boxes, color)
}
