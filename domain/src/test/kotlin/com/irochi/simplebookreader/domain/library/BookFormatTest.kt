package com.irochi.simplebookreader.domain.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class BookFormatTest {
    @Test
    fun `a pdf file name is a PDF book whatever the letter case`() {
        assertEquals(BookFormat.PDF, BookFormat.ofFileName("Deep Learning 4.PDF"))
    }

    @Test
    fun `an epub file name is an EPUB book`() {
        assertEquals(BookFormat.EPUB, BookFormat.ofFileName("novel.epub"))
    }

    @Test
    fun `other files are not books`() {
        assertNull(BookFormat.ofFileName("notes.txt"))
        assertNull(BookFormat.ofFileName("pdf"))
    }
}
