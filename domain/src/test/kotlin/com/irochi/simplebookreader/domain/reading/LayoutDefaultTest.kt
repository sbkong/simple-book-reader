package com.irochi.simplebookreader.domain.reading

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class LayoutDefaultTest {
    private val everyMode = listOf(
        ViewMode.SinglePage,
        ViewMode.Spread(coverAlone = false),
        ViewMode.Spread(coverAlone = true),
        ViewMode.SlidingSpread,
        ViewMode.Continuous,
    )

    @Test
    fun `every layout is kept in words and read back the same`() {
        val every = everyMode.flatMap { mode ->
            PageTurnDirection.entries.flatMap { direction ->
                PageFit.entries.flatMap { fit -> listOf(false, true).map { ReadingLayout(mode, direction, it, fit) } }
            }
        }

        assertEquals(40, every.size, "five ways of showing pages, two directions, two fits, margins in or out")
        every.forEach { layout -> assertEquals(layout, layoutKept(layout.kept()), layout.kept()) }
    }

    @Test
    fun `a layout is kept by the names of its parts in one order`() {
        val leftward = PageTurnDirection.RIGHT_TO_LEFT
        val facing = ReadingLayout(ViewMode.Spread(coverAlone = true), leftward, cropMargins = true, PageFit.WIDTH)
        assertEquals("SPREAD_COVER_ALONE,RIGHT_TO_LEFT,CROPPED,WIDTH", facing.kept())
        assertEquals("SINGLE_PAGE,LEFT_TO_RIGHT,WHOLE,WHOLE_PAGE", ReadingLayout.DEFAULT.kept())
        val coverBeside = ReadingLayout.DEFAULT.copy(mode = ViewMode.Spread(coverAlone = false))
        assertEquals("SPREAD,LEFT_TO_RIGHT,WHOLE,WHOLE_PAGE", coverBeside.kept())
    }

    @Test
    fun `a zoom locked for a book is not kept for all books`() {
        val locked = ReadingLayout.DEFAULT.copy(lockedZoom = Zoom(2f, 10f, 20f))

        assertEquals(ReadingLayout.DEFAULT.kept(), locked.kept())
        assertNull(layoutKept(locked.kept())?.lockedZoom)
    }

    @Test
    fun `nothing kept, or something that cannot be read, is no layout`() {
        assertNull(layoutKept(null))
        assertNull(layoutKept(""))
        assertNull(layoutKept("SINGLE_PAGE"))
        assertNull(layoutKept("SINGLE_PAGE,LEFT_TO_RIGHT,WHOLE"))
        assertNull(layoutKept("PAGES,LEFT_TO_RIGHT,WHOLE,WHOLE_PAGE"))
        assertNull(layoutKept("SINGLE_PAGE,UPWARDS,WHOLE,WHOLE_PAGE"))
        assertNull(layoutKept("SINGLE_PAGE,LEFT_TO_RIGHT,WHOLE,NARROW"))
        val odd = layoutKept("SINGLE_PAGE,LEFT_TO_RIGHT,SOMETHING,WIDTH")
        assertEquals(ReadingLayout.DEFAULT.copy(fit = PageFit.WIDTH), odd, "margins stay unless it says they are cut")
    }

    @Test
    fun `where no layout can be chosen for all books there is none`() = runTest {
        NoLayoutDefault.save(ReadingLayout.DEFAULT)

        assertNull(NoLayoutDefault.layout().first())
    }
}
