package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BookViewTest {
    private val coverAlone = ViewMode.Spread(coverAlone = true)
    private val pairsFromStart = ViewMode.Spread(coverAlone = false)

    private fun pages(vararg numbers: Int) = numbers.map { PageIndex.ofPageNumber(it) }

    /** Every view from the first page to the end, as page numbers, by turning forward. */
    private fun walk(pageCount: Int, mode: ViewMode): List<List<Int>> {
        val count = PageCount(pageCount)
        val views = mutableListOf<List<Int>>()
        var anchor = anchorOf(PageIndex(0), count, mode)
        while (true) {
            views += visiblePages(anchor, count, mode).map { it.pageNumber }
            val next = nextAnchor(anchor, count, mode)
            if (next == anchor) return views
            anchor = next
        }
    }

    @Test
    fun `single page view shows one page at a time`() {
        assertEquals(listOf(listOf(1), listOf(2), listOf(3)), walk(3, ViewMode.SinglePage))
    }

    @Test
    fun `a ten page book with the cover alone opens as 1, 2-3, 4-5, 6-7, 8-9, 10`() {
        assertEquals(
            listOf(listOf(1), listOf(2, 3), listOf(4, 5), listOf(6, 7), listOf(8, 9), listOf(10)),
            walk(10, coverAlone),
        )
    }

    @Test
    fun `without a cover page the spreads pair from the first page and an odd last page stands alone`() {
        assertEquals(listOf(listOf(1, 2), listOf(3, 4), listOf(5)), walk(5, pairsFromStart))
        assertEquals(listOf(listOf(1, 2), listOf(3, 4)), walk(4, pairsFromStart))
    }

    @Test
    fun `turning one page at a time slides the two page window and stops at the last pair`() {
        assertEquals(
            listOf(listOf(1, 2), listOf(2, 3), listOf(3, 4), listOf(4, 5)),
            walk(5, ViewMode.SlidingSpread),
        )
    }

    @Test
    fun `in one scrolling column the page at the top is the one being read and pages follow one by one`() {
        assertEquals(listOf(listOf(1), listOf(2), listOf(3)), walk(3, ViewMode.Continuous))
        assertEquals(PageIndex(2), anchorOf(PageIndex(9), PageCount(3), ViewMode.Continuous))
        assertEquals(PageIndex(1), previousAnchor(PageIndex(2), PageCount(3), ViewMode.Continuous))
    }

    @Test
    fun `a one page book shows that page in every mode`() {
        val modes = listOf(ViewMode.SinglePage, coverAlone, pairsFromStart, ViewMode.SlidingSpread, ViewMode.Continuous)
        modes.forEach { mode ->
            assertEquals(listOf(listOf(1)), walk(1, mode), "$mode")
        }
    }

    @Test
    fun `turning back retraces the same views`() {
        val count = PageCount(10)
        var anchor = anchorOf(PageIndex.ofPageNumber(10), count, coverAlone)
        val views = mutableListOf(visiblePages(anchor, count, coverAlone).map { it.pageNumber })
        repeat(6) {
            anchor = previousAnchor(anchor, count, coverAlone)
            views += visiblePages(anchor, count, coverAlone).map { it.pageNumber }
        }

        assertEquals(
            listOf(listOf(10), listOf(8, 9), listOf(6, 7), listOf(4, 5), listOf(2, 3), listOf(1), listOf(1)),
            views,
        )
        assertEquals(PageIndex(2), previousAnchor(PageIndex(3), PageCount(5), ViewMode.SlidingSpread))
        assertEquals(PageIndex(0), previousAnchor(PageIndex(0), PageCount(5), ViewMode.SlidingSpread))
    }

    /** What is on screen in a ten page book after switching to [mode] while reading [pageNumber]. */
    private fun shownAfterSwitching(pageNumber: Int, mode: ViewMode): List<PageIndex> {
        val count = PageCount(10)
        return visiblePages(anchorOf(PageIndex.ofPageNumber(pageNumber), count, mode), count, mode)
    }

    @Test
    fun `changing the view keeps the page being read on screen`() {
        assertEquals(pages(4, 5), shownAfterSwitching(5, coverAlone))
        assertEquals(pages(5, 6), shownAfterSwitching(5, pairsFromStart))
        assertEquals(pages(5, 6), shownAfterSwitching(6, pairsFromStart))
        assertEquals(pages(4, 5), shownAfterSwitching(4, coverAlone))
        assertEquals(pages(9, 10), shownAfterSwitching(10, ViewMode.SlidingSpread))
        assertEquals(pages(7), shownAfterSwitching(7, ViewMode.SinglePage))
    }

    @Test
    fun `in a left to right book the next page is on the right and the pages read left to right`() {
        val direction = PageTurnDirection.LEFT_TO_RIGHT

        assertEquals(Side.RIGHT, direction.forwardSide)
        assertEquals(pages(2, 3), direction.leftToRight(pages(2, 3)))
    }

    @Test
    fun `in a right to left book the next page is on the left and the first page sits on the right`() {
        val direction = PageTurnDirection.RIGHT_TO_LEFT

        assertEquals(Side.LEFT, direction.forwardSide)
        assertEquals(pages(3, 2), direction.leftToRight(pages(2, 3)))
    }
}
