package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ContentBounds

/** One change to the pages of a book: a blank page put in, a page taken out, or a page turned on its side. */
sealed interface PageEdit {
    /** The page the change is about, as the pages are numbered before it. */
    val page: PageIndex

    /**
     * A blank page the size of [page], put in before it, or with [after] behind it. The pages from
     * there on move back by one.
     */
    data class AddBlank(override val page: PageIndex, val after: Boolean) : PageEdit {
        /** Where the blank page stands once it is in. */
        val at: PageIndex get() = if (after) PageIndex(page.value + 1) else page
    }

    /** The page is taken out with everything on it. The pages after it move up by one. */
    data class Remove(override val page: PageIndex) : PageEdit

    /** The page is turned a quarter, the way a clock's hands go or against it. */
    data class Rotate(override val page: PageIndex, val clockwise: Boolean) : PageEdit

    /** Where the page that was at [before] stands afterwards; null when it is the one taken out. */
    fun placeOf(before: PageIndex): PageIndex? = when (this) {
        is AddBlank -> if (before.value >= at.value) PageIndex(before.value + 1) else before
        is Remove -> movedUp(before)
        is Rotate -> before
    }

    /** How many pages a book of [before] pages has afterwards. */
    fun countAfter(before: PageCount): PageCount = when (this) {
        is AddBlank -> PageCount(before.value + 1)
        is Remove -> PageCount(before.value - 1)
        is Rotate -> before
    }

    /** Whether a book of [count] pages can be changed so: the page is in it, and a page is left afterwards. */
    fun fits(count: PageCount): Boolean = page.value < count.value && (this !is Remove || count.value > 1)

    /**
     * The page to show once the change is made, for a reader who was looking at [page]: the new
     * page, or what took its place.
     */
    fun shownAfter(count: PageCount): PageIndex = when (this) {
        is AddBlank -> at
        is Remove -> PageIndex(page.value.coerceAtMost(countAfter(count).value - 1))
        is Rotate -> page
    }

    /** Whether the book's first page is another afterwards, or looks another way, so that its cover is too. */
    val changesTheFront: Boolean get() = this is AddBlank && at.value == 0 || this !is AddBlank && page.value == 0
}

private fun PageEdit.Remove.movedUp(before: PageIndex): PageIndex? = when {
    before == page -> null
    before.value > page.value -> PageIndex(before.value - 1)
    else -> before
}

/**
 * What was drawn on a page, as it is after [edit]: moved along with its page, gone with it, or
 * turned with it. [shape] is how tall the turned page was for its width before it was turned;
 * a line keeps its thickness on the paper, which is another share of the page's new width.
 */
fun PageAnnotation.after(edit: PageEdit, shape: Float): PageAnnotation? {
    val moved = edit.placeOf(page)?.let(::onPage) ?: return null
    return if (edit is PageEdit.Rotate && edit.page == page) Quarter(edit.clockwise, shape).turned(moved) else moved
}

/** The same on another page. */
private fun PageAnnotation.onPage(place: PageIndex): PageAnnotation = when (this) {
    is PageAnnotation.Ink -> copy(page = place)
    is PageAnnotation.Highlight -> copy(page = place)
    is PageAnnotation.Note -> copy(page = place)
}

/** A mark on one of the file's own annotations, as it is after [edit]; null when its page is gone. */
fun FileMark.after(edit: PageEdit): FileMark? = edit.placeOf(page)?.let { copy(page = it) }

/** A quarter turn of a page that was [shape] times as tall as wide. */
private class Quarter(private val clockwise: Boolean, private val shape: Float) {
    fun turned(drawn: PageAnnotation): PageAnnotation = when (drawn) {
        is PageAnnotation.Ink -> drawn.copy(stroke = turned(drawn.stroke))
        is PageAnnotation.Highlight -> drawn.copy(boxes = drawn.boxes.map(::turned))
        is PageAnnotation.Note -> drawn.copy(at = turned(drawn.at))
    }

    /** Turning the way of a clock, the page's top left corner becomes its top right. */
    private fun turned(point: PagePoint): PagePoint =
        if (clockwise) PagePoint(1f - point.y, point.x) else PagePoint(point.y, 1f - point.x)

    private fun turned(box: ContentBounds): ContentBounds {
        val one = turned(PagePoint(box.left, box.top))
        val other = turned(PagePoint(box.right, box.bottom))
        return ContentBounds(minOf(one.x, other.x), minOf(one.y, other.y), maxOf(one.x, other.x), maxOf(one.y, other.y))
    }

    /** The page's new width is its old height, so the same thickness is a smaller or larger share of it. */
    private fun turned(stroke: Stroke): Stroke =
        stroke.copy(points = stroke.points.map(::turned), widthOfPage = stroke.widthOfPage / shape)
}
