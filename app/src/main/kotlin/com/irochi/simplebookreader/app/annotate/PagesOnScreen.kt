package com.irochi.simplebookreader.app.annotate

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation

/**
 * A page on the screen that lines can be drawn on: where its picture lies, once it has been laid
 * out, and what a line drawn across that picture leaves on the page.
 */
internal class PageOnScreen(val page: PageIndex) {
    var where: LayoutCoordinates? = null

    /** The lines [tool] leaves on this page of a line given in this page's own pixels, in a picture so large. */
    var linesOf: (Tool, DrawnLine, IntSize) -> List<PageAnnotation> = { _, _, _ -> emptyList() }
}

/**
 * The pages now on the screen. A line begun on one of them and carried over others is kept on
 * each page it crossed, as that page's own line: with two pages side by side a line can be drawn
 * from one onto the other.
 */
internal class PagesOnScreen {
    private val pages = mutableMapOf<PageIndex, PageOnScreen>()

    fun put(page: PageOnScreen) {
        pages[page.page] = page
    }

    /** Takes [page] off, unless another has taken its place already. */
    fun remove(page: PageOnScreen) {
        if (pages[page.page] === page) pages -= page.page
    }

    /**
     * What a line drawn with [tool], given in the pixels of the page it began on, leaves on every
     * page on the screen: the pages in their order in the book, and on each the stretches of the
     * line that lie on it.
     */
    fun linesAcross(begun: PageOnScreen, tool: Tool, drawn: DrawnLine): List<PageAnnotation> {
        val from = begun.where?.takeIf { it.isAttached } ?: return emptyList()
        return pages.values.sortedBy { it.page.value }.flatMap { other ->
            val there = other.where?.takeIf { it.isAttached }
            if (there == null) {
                emptyList()
            } else {
                val seenFromThere = DrawnLine(drawn.spots.map { there.localPositionOf(from, it) }, drawn.pressures)
                other.linesOf(tool, seenFromThere, there.size)
            }
        }
    }
}

internal val LocalPagesOnScreen = staticCompositionLocalOf { PagesOnScreen() }
