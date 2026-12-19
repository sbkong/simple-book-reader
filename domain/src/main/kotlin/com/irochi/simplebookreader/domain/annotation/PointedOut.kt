package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.reading.ContentBounds

/**
 * What is pointed out to a reader who asks where this is: itself and, one stroke being one thing,
 * every other stretch of its stroke among [all], on whatever page each lies.
 */
fun PageAnnotation.pointedOutAmong(all: List<PageAnnotation>): List<PageAnnotation> =
    listOf(this) + otherStretchesAmong(all)

/**
 * The box on its page this is found in, as it is drawn: a line as thick as it is, marked text
 * over all its words, a note as the small sheet below and to the right of its pin. [pageAspect]
 * is the page's width divided by its height. The box never leaves the page. Null for marked text
 * that marks nothing.
 */
fun PageAnnotation.boxOnPage(pageAspect: Float): PageBox? = when (this) {
    is PageAnnotation.Ink -> boxAsDrawn(listOf(this), pageAspect)
    is PageAnnotation.Highlight ->
        boxes.reduceOrNull(ContentBounds::union)?.let { PageBox(it.left, it.top, it.right, it.bottom) }
    is PageAnnotation.Note ->
        PageBox(at.x, at.y, minOf(at.x + NOTE_SHEET, 1f), minOf(at.y + NOTE_SHEET * pageAspect, 1f))
}
