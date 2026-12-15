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
internal suspend fun fittedToText(annotation: PageAnnotation, pages: PageSource): PageAnnotation =
    widthOverText(annotation, pages)?.let { annotation.asWideAs(it) } ?: annotation

/**
 * The stretches one stroke left on several pages, fitted to the text as one line: all of them as
 * thick as the first stretch that lies over text makes it. Fitted each by itself, one stroke would
 * be thick over one page's text, thin over another's, and as drawn where it crosses no text.
 */
internal suspend fun fittedTogether(stretches: List<PageAnnotation>, pages: PageSource): List<PageAnnotation> {
    val width = stretches.firstNotNullOfOrNull { widthOverText(it, pages) } ?: return stretches
    return stretches.map { it.asWideAs(width) }
}

/** How thick the text under [annotation] makes a line drawn over it; null where it is no line or lies over no text. */
private suspend fun widthOverText(annotation: PageAnnotation, pages: PageSource): Float? {
    val line = annotation as? PageAnnotation.Ink ?: return null
    val points = line.stroke.points
    val tallest = pages.textBoxesBetween(line.page, points.first(), points.last()).maxOfOrNull { it.height }
    val shape = pages.pageShapes(cropMargins = false).getOrNull(line.page.value)
    return if (tallest == null || shape == null) null else tallest * shape * SPARE
}

private fun PageAnnotation.asWideAs(width: Float): PageAnnotation =
    if (this is PageAnnotation.Ink) copy(stroke = stroke.copy(widthOfPage = width)) else this

/** A line drawn along text is a little thicker than the letters are tall. */
private const val SPARE = 1.15f
