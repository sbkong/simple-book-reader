package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds

/** One line of text that holds everything about the annotation except its page. */
fun encodeAnnotation(annotation: PageAnnotation): String = when (annotation) {
    is PageAnnotation.Ink -> listOf(
        INK,
        annotation.stroke.color.argb,
        annotation.stroke.widthOfPage,
        annotation.stroke.kind.name,
        annotation.stroke.points.joinToString(" ") { "${it.x},${it.y}" },
    ).joinToString(FIELD)
    is PageAnnotation.Highlight -> listOf(
        HIGHLIGHT,
        annotation.color.argb,
        annotation.boxes.joinToString(" ") { edges(it).joinToString(",") },
    ).joinToString(FIELD)
    // The text comes last so it may hold anything, the field separator included.
    is PageAnnotation.Note ->
        listOf(NOTE, "${annotation.at.x},${annotation.at.y}", annotation.text).joinToString(FIELD)
}

/** Reads a line written by [encodeAnnotation]. Null for anything else: stored text is checked, not trusted. */
fun decodeAnnotation(page: PageIndex, line: String): PageAnnotation? {
    val kind = line.substringBefore(FIELD)
    val rest = line.substringAfter(FIELD, missingDelimiterValue = "")
    return when (kind) {
        INK -> decodeInk(page, rest.split(FIELD))
        HIGHLIGHT -> decodeHighlight(page, rest.split(FIELD))
        NOTE -> pointOrNull(rest.substringBefore(FIELD))
            ?.let { PageAnnotation.Note(page, it, rest.substringAfter(FIELD, "")) }
        else -> null
    }
}

private fun decodeInk(page: PageIndex, fields: List<String>): PageAnnotation? =
    fields.takeIf { it.size == INK_FIELDS }
        ?.let(::penOrNull)
        ?.let { pen -> strokeOrNull(fields[INK_FIELDS - 1].split(" ").map(::pointOrNull), pen) }
        ?.let { PageAnnotation.Ink(page, it) }

/** The colour, thickness and kind of pen a stroke was drawn with. */
private class Pen(val color: InkColor, val width: Float, val kind: PenKind)

private fun penOrNull(fields: List<String>): Pen? {
    val color = fields[0].toIntOrNull()
    val width = fields[1].toFloatOrNull()?.takeIf { it > 0f }
    val kind = PenKind.entries.firstOrNull { it.name == fields[2] }
    return if (color == null || width == null || kind == null) null else Pen(InkColor(color), width, kind)
}

/** A stroke through the points, or null when there are none or one of them could not be read. */
private fun strokeOrNull(points: List<PagePoint?>, pen: Pen): Stroke? {
    val read = points.filterNotNull()
    return if (read.isEmpty() || read.size != points.size) null else Stroke(read, pen.color, pen.width, pen.kind)
}

private fun decodeHighlight(page: PageIndex, fields: List<String>): PageAnnotation? {
    val color = fields.firstOrNull()?.toIntOrNull()
    val boxes = fields.getOrNull(1)?.split(" ")?.map(::boundsOrNull).orEmpty()
    return if (color == null || boxes.isEmpty() || boxes.any { it == null }) {
        null
    } else {
        PageAnnotation.Highlight(page, boxes.filterNotNull(), InkColor(color))
    }
}

private fun pointOrNull(text: String): PagePoint? {
    val numbers = text.split(",").mapNotNull { it.toFloatOrNull() }
    return if (numbers.size == 2 && numbers.all { it in 0f..1f }) PagePoint(numbers[0], numbers[1]) else null
}

private fun boundsOrNull(text: String): ContentBounds? {
    val edges = text.split(",").mapNotNull { it.toFloatOrNull() }
    if (edges.size != BOX_EDGES || edges.any { it !in 0f..1f }) return null
    return if (edges[0] < edges[2] && edges[1] < edges[BOX_EDGES - 1]) {
        ContentBounds(edges[0], edges[1], edges[2], edges[BOX_EDGES - 1])
    } else {
        null
    }
}

private fun edges(box: ContentBounds) = listOf(box.left, box.top, box.right, box.bottom)

private const val INK = "I"
private const val HIGHLIGHT = "H"
private const val NOTE = "N"
private const val FIELD = "|"
private const val INK_FIELDS = 4
private const val BOX_EDGES = 4
