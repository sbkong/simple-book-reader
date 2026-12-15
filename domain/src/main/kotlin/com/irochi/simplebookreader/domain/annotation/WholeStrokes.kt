package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex

/**
 * Every other stretch, among [all], of the strokes these lines are stretches of: each once, and
 * none of these lines themselves. One stroke is one thing, so what is done to these is done to
 * those as well.
 */
fun List<PageAnnotation>.otherStretchesAmong(all: List<PageAnnotation>): List<PageAnnotation> =
    flatMap { it.otherStretchesAmong(all) }.distinct().filter { it !in this }

/**
 * These lines as strokes of their own, as copies are: the stretches of one stroke still bear one
 * name, but a new one, which [named] gives. Without that a copy would be rubbed out with the
 * stroke it was copied from.
 */
fun List<PageAnnotation>.asStrokesOfTheirOwn(named: () -> String): List<PageAnnotation> {
    val names = mutableMapOf<String, String>()
    return map { line ->
        val whole = (line as? PageAnnotation.Ink)?.stroke?.whole
        if (line is PageAnnotation.Ink && whole != null) {
            line.copy(stroke = line.stroke.copy(whole = names.getOrPut(whole, named)))
        } else {
            line
        }
    }
}

/** The box around the lines on each page that has any of [annotations]. */
fun boxesByPage(annotations: List<PageAnnotation>): List<PageBox> =
    annotations.groupBy { it.page }.values.mapNotNull(::boxAround)

/**
 * As far towards [dx] and [dy] as every one of [boxes] can go and stay on its own page. A stroke
 * that runs over the edge between two pages lies against that edge on both, so it does not move
 * across it: it moves along it.
 */
fun shiftWithinAll(boxes: List<PageBox>, dx: Float, dy: Float): Shift =
    boxes.fold(Shift(dx, dy)) { shift, box -> box.shiftWithin(shift.dx, shift.dy) }

/**
 * [line] takes the look [styled] gives it, and so does every other stretch of its stroke, on
 * whatever page it lies, in the same step. [joins] is as with [Drafts.rubbed].
 */
fun Drafts.restyledBy(line: PageAnnotation, joins: Boolean, styled: (PageAnnotation) -> PageAnnotation?): Drafts =
    (listOf(line) + line.otherStretchesAmong(pending)).foldIndexed(this) { index, drafts, stretch ->
        drafts.rubbed(stretch, listOfNotNull(styled(stretch)), joins = joins || index > 0)
    }

/**
 * These lines, copied on the page [origin], as they are put down on [page]: a stretch that lay so
 * many pages further on lies as many pages further on again, if [there] says that page can take
 * it; a stretch with nowhere to go is left out.
 */
fun List<PageAnnotation>.putDownOn(page: PageIndex, origin: PageIndex, there: (Int) -> Boolean): List<PageAnnotation> =
    mapNotNull { line ->
        val target = page.value + line.page.value - origin.value
        if (target == page.value || (target >= 0 && there(target))) line.on(PageIndex(target)) else null
    }

/** The same annotation on another page. */
fun PageAnnotation.on(page: PageIndex): PageAnnotation = when (this) {
    is PageAnnotation.Ink -> copy(page = page)
    is PageAnnotation.Highlight -> copy(page = page)
    is PageAnnotation.Note -> copy(page = page)
}
