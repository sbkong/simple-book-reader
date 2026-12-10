package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.PageAnnotation

/** Whether [annotation] is a line of a tool the reader wants made as thick as the text it is drawn over. */
internal fun fitsText(annotation: PageAnnotation, tools: MoreTools): Boolean =
    annotation is PageAnnotation.Ink && annotation.stroke.kind.family in tools.fitText

/**
 * The line made as thick as the text between its two ends is tall, with a little to spare, so
 * that a highlighter or a tape drawn along a line of text covers just that line. Where there is
 * no text under it, or the page's shape is not known, the line stays as it was drawn.
 */
internal suspend fun fittedToText(annotation: PageAnnotation, pages: PageSource): PageAnnotation {
    val line = annotation as? PageAnnotation.Ink ?: return annotation
    val points = line.stroke.points
    val tallest = pages.textBoxesBetween(line.page, points.first(), points.last()).maxOfOrNull { it.height }
    val shape = pages.pageShapes(cropMargins = false).getOrNull(line.page.value)
    val width = if (tallest == null || shape == null) null else tallest * shape * SPARE
    return if (width == null) line else line.copy(stroke = line.stroke.copy(widthOfPage = width))
}

/** A line drawn along text is a little thicker than the letters are tall. */
private const val SPARE = 1.15f
