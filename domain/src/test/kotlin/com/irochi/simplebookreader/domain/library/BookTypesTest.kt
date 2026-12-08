package com.irochi.simplebookreader.domain.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class BookTypesTest {
    @Test
    fun `a one page document is the smallest document`() {
        assertEquals(1, PageCount(1).value)
        assertThrows(IllegalArgumentException::class.java) { PageCount(0) }
    }

    @Test
    fun `a book id keeps its text and cannot be blank`() {
        assertEquals("abc", BookId("abc").value)
        assertThrows(IllegalArgumentException::class.java) { BookId(" ") }
    }
}
