package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds

/** One line of text that holds everything about the annotation except its page. */
fun encodeAnnotation(annotation: PageAnnotation): String = when (annotation) {
    is PageAnnotation.Ink -> listOf(
        INK,
        annotation.stroke.color.argb,
        annotation.stroke.widthOfPage,
        kindWritten(annotation.stroke),
        spots(annotation.stroke),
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

private fun decodeHighlight(page: PageIndex, fields: List<String>): PageAnnotation? {
    val color = fields.firstOrNull()?.toIntOrNull()
    val boxes = fields.getOrNull(1)?.split(" ")?.map(::boundsOrNull).orEmpty()
    return if (color == null || boxes.isEmpty() || boxes.any { it == null }) {
        null
    } else {
        PageAnnotation.Highlight(page, boxes.filterNotNull(), InkColor(color))
    }
}

internal fun pointOrNull(text: String): PagePoint? {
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
private const val BOX_EDGES = 4
