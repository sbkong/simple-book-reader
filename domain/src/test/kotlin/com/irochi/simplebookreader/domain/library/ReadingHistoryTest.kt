package com.irochi.simplebookreader.domain.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ReadingHistoryTest {
    private fun book(id: String) = Book(BookId(id), "Book $id", BookFormat.PDF, PageCount(1), 1L)

    private val a = book("a")
    private val b = book("b")
    private val c = book("c")

    @Test
    fun `the books read most recently come first and books never opened are left out`() {
        val reads = mapOf(a.id to 100L, c.id to 300L)

        assertEquals(listOf(c, a), recentBooks(listOf(a, b, c), reads))
    }

    @Test
    fun `a book that has left the library is not among them`() {
        val reads = mapOf(a.id to 100L, BookId("deleted") to 900L)

        assertEquals(listOf(a), recentBooks(listOf(a, b), reads))
    }

    @Test
    fun `no more than the limit are shown and the oldest reads drop off first`() {
        val many = (1..12).map { book("n$it") }
        val reads = many.mapIndexed { index, book -> book.id to index.toLong() }.toMap()

        val recent = recentBooks(many, reads)

        assertEquals(RECENT_BOOKS, recent.size)
        assertEquals("n12", recent.first().id.value)
        assertEquals("n5", recent.last().id.value)
        assertEquals(listOf(many.last()), recentBooks(many, reads, limit = 1))
    }

    @Test
    fun `with nothing read yet there is nothing to show`() {
        assertEquals(emptyList<Book>(), recentBooks(listOf(a, b), emptyMap()))
    }
}
