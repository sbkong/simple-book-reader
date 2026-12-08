package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import kotlin.math.max
import kotlin.math.min

/** How many pages are on screen at once and how they advance. */
sealed interface ViewMode {
    data object SinglePage : ViewMode

    /** Two facing pages that turn together, like an open book. With [coverAlone] the first page stands by itself. */
    data class Spread(val coverAlone: Boolean) : ViewMode

    /** Two pages side by side that advance one page at a time: 1-2, 2-3, 3-4. */
    data object SlidingSpread : ViewMode

    /** Every page in one column the reader scrolls through. The page at the top is the one being read. */
    data object Continuous : ViewMode
}

enum class Side { LEFT, RIGHT }

/** Which way the book reads. It decides where the next page is and how facing pages are placed. */
enum class PageTurnDirection {
    LEFT_TO_RIGHT,
    RIGHT_TO_LEFT,
    ;

    /** The side of the screen the reader goes to for the next page. */
    val forwardSide: Side get() = if (this == LEFT_TO_RIGHT) Side.RIGHT else Side.LEFT

    /** Places pages given in reading order as they appear on screen from left to right. */
    fun <T> leftToRight(inReadingOrder: List<T>): List<T> =
        if (this == LEFT_TO_RIGHT) inReadingOrder else inReadingOrder.reversed()
}

/**
 * The anchor is the first page of what is on screen. This returns the anchor of the view that
 * shows [page], so changing the view mode keeps the page being read visible.
 */
fun anchorOf(page: PageIndex, pageCount: PageCount, mode: ViewMode): PageIndex {
    val last = pageCount.value - 1
    val index = min(page.value, last)
    return PageIndex(
        when (mode) {
            ViewMode.SinglePage, ViewMode.Continuous -> index
            is ViewMode.Spread -> spreadStart(index, mode.coverAlone)
            ViewMode.SlidingSpread -> min(index, max(last - 1, 0))
        },
    )
}

/** The pages on screen, in reading order, for the view anchored at [anchor]. */
fun visiblePages(anchor: PageIndex, pageCount: PageCount, mode: ViewMode): List<PageIndex> {
    val first = anchorOf(anchor, pageCount, mode).value
    val width = when (mode) {
        ViewMode.SinglePage, ViewMode.Continuous -> 1
        is ViewMode.Spread -> if (mode.coverAlone && first == 0) 1 else 2
        ViewMode.SlidingSpread -> 2
    }
    return (first until min(first + width, pageCount.value)).map(::PageIndex)
}

/** The anchor after turning forward once. At the end of the book it stays where it is. */
fun nextAnchor(anchor: PageIndex, pageCount: PageCount, mode: ViewMode): PageIndex {
    val current = anchorOf(anchor, pageCount, mode)
    val step = if (mode == ViewMode.SlidingSpread) 1 else visiblePages(current, pageCount, mode).size
    // Past the end, anchorOf brings the candidate back to the view already on screen.
    return anchorOf(PageIndex(current.value + step), pageCount, mode)
}

/** The anchor after turning back once. At the start of the book it stays where it is. */
fun previousAnchor(anchor: PageIndex, pageCount: PageCount, mode: ViewMode): PageIndex {
    val current = anchorOf(anchor, pageCount, mode)
    return if (current.value == 0) current else anchorOf(PageIndex(current.value - 1), pageCount, mode)
}

private fun spreadStart(index: Int, coverAlone: Boolean): Int = when {
    !coverAlone -> index - index % 2
    index == 0 -> 0
    else -> index - (index - 1) % 2
}
