package com.irochi.simplebookreader.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class PageIndexTest {
    @Test
    fun `the first page is index zero and is shown to the reader as page 1`() {
        assertEquals(1, PageIndex(0).pageNumber)
    }

    @Test
    fun `a page number the reader types maps back to its index`() {
        assertEquals(PageIndex(41), PageIndex.ofPageNumber(42))
        assertEquals(42, PageIndex.ofPageNumber(42).pageNumber)
    }

    @Test
    fun `a negative index cannot exist`() {
        assertThrows(IllegalArgumentException::class.java) { PageIndex(-1) }
    }

    @Test
    fun `page number zero cannot exist`() {
        assertThrows(IllegalArgumentException::class.java) { PageIndex.ofPageNumber(0) }
    }
}
