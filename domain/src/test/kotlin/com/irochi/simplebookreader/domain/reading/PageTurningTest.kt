package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PageTurningTest {
    private val tenPages = PageCount(10)

    @Test
    fun `a book never opened starts on its first page`() {
        assertEquals(PageIndex(0), startingPage(saved = null, pageCount = tenPages))
    }

    @Test
    fun `a book read before reopens where the reader stopped`() {
        assertEquals(PageIndex(4), startingPage(saved = PageIndex(4), pageCount = tenPages))
        assertEquals(PageIndex(9), startingPage(saved = PageIndex(9), pageCount = tenPages))
    }

    @Test
    fun `a saved page beyond the end opens the last page`() {
        assertEquals(PageIndex(9), startingPage(saved = PageIndex(10), pageCount = tenPages))
    }

    @Test
    fun `turning forward moves one page and stops at the last page`() {
        assertEquals(PageIndex(1), nextPage(PageIndex(0), tenPages))
        assertEquals(PageIndex(9), nextPage(PageIndex(8), tenPages))
        assertEquals(PageIndex(9), nextPage(PageIndex(9), tenPages))
    }

    @Test
    fun `turning back moves one page and stops at the first page`() {
        assertEquals(PageIndex(8), previousPage(PageIndex(9)))
        assertEquals(PageIndex(0), previousPage(PageIndex(1)))
        assertEquals(PageIndex(0), previousPage(PageIndex(0)))
    }
}
