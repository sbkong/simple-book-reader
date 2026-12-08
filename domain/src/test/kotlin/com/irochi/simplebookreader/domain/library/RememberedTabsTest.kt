package com.irochi.simplebookreader.domain.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RememberedTabsTest {
    private val pdf = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val epub = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 2L)
    private val third = Book(BookId("b3"), "Third", BookFormat.PDF, PageCount(9), 3L)
    private val library = listOf(third, epub, pdf)

    private fun tabOf(book: Book) = OpenTab(book.id, book.format, book.title)

    @Test
    fun `open books come back in the order they were opened with the same one on screen`() {
        val tabs = OpenTabs().opened(tabOf(pdf)).opened(tabOf(epub)).opened(tabOf(third)).selected(epub.id)

        val back = RememberedTabs.decoded(tabs.remembered().encoded()).among(library)

        assertEquals(tabs, back)
        assertEquals(tabOf(epub), back.shown)
    }

    @Test
    fun `the library being on screen is remembered too`() {
        val tabs = OpenTabs().opened(tabOf(pdf)).opened(tabOf(epub)).library()

        val back = RememberedTabs.decoded(tabs.remembered().encoded()).among(library)

        assertEquals(tabs, back)
        assertNull(back.shown)
    }

    @Test
    fun `nothing remembered or nothing open gives no tabs`() {
        assertEquals(RememberedTabs(), RememberedTabs.decoded(null))
        assertEquals(RememberedTabs(), RememberedTabs.decoded(""))
        assertEquals(RememberedTabs(), RememberedTabs.decoded(OpenTabs().remembered().encoded()))
        assertEquals(OpenTabs(), RememberedTabs().among(library))
    }

    @Test
    fun `a book that has left the library does not come back and the others keep their order`() {
        val remembered = RememberedTabs(listOf(pdf.id, BookId("deleted"), third.id), current = third.id)

        val back = remembered.among(library)

        assertEquals(listOf(tabOf(pdf), tabOf(third)), back.tabs)
        assertEquals(tabOf(third), back.shown)
    }

    @Test
    fun `when the book that was on screen is gone the library is shown and the rest stay open`() {
        val remembered = RememberedTabs(listOf(pdf.id, epub.id), current = BookId("deleted"))

        val back = remembered.among(library)

        assertEquals(listOf(tabOf(pdf), tabOf(epub)), back.tabs)
        assertNull(back.shown)
        assertEquals(OpenTabs(), remembered.among(emptyList()))
    }

    @Test
    fun `a tab takes the name the book has now and a book is never opened twice`() {
        val renamed = pdf.copy(title = "Deep Learning, second reading")
        val remembered = RememberedTabs(listOf(pdf.id, pdf.id), current = pdf.id)

        val back = remembered.among(listOf(renamed))

        assertEquals(listOf(OpenTab(pdf.id, BookFormat.PDF, "Deep Learning, second reading")), back.tabs)
    }

    @Test
    fun `what is written is one line for the book on screen and one for each open book`() {
        val remembered = RememberedTabs(listOf(pdf.id, epub.id), current = epub.id)

        assertEquals("e1\nb1\ne1", remembered.encoded())
        assertEquals("\nb1\ne1", remembered.copy(current = null).encoded())
        assertEquals(remembered, RememberedTabs.decoded("e1\nb1\ne1"))
        assertEquals(RememberedTabs(listOf(pdf.id)), RememberedTabs.decoded("\nb1\n"))
    }
}
