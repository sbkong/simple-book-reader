package com.irochi.simplebookreader.domain.library

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ProbeByFormatTest {
    private val file = StoredBookFile("/books/b1")
    private val probe = ProbeByFormat(
        mapOf(
            BookFormat.PDF to BookProbe { _, _ -> ProbeResult.Readable(PageCount(10)) },
            BookFormat.EPUB to BookProbe { _, _ -> ProbeResult.Corrupted },
        ),
    )

    @Test
    fun `each kind of book is examined by the engine that reads it`() = runTest {
        assertEquals(ProbeResult.Readable(PageCount(10)), probe.probe(file, BookFormat.PDF))
        assertEquals(ProbeResult.Corrupted, probe.probe(file, BookFormat.EPUB))
    }

    @Test
    fun `the kinds of book that can be read are those with an engine`() {
        assertEquals(setOf(BookFormat.PDF, BookFormat.EPUB), probe.formats)
        val pdfOnly = ProbeByFormat(mapOf(BookFormat.PDF to BookProbe { _, _ -> ProbeResult.Corrupted }))
        assertEquals(setOf(BookFormat.PDF), pdfOnly.formats)
    }

    @Test
    fun `a kind of book without an engine cannot be read`() = runTest {
        val pdfOnly = ProbeByFormat(mapOf(BookFormat.PDF to BookProbe { _, _ -> ProbeResult.Readable(PageCount(1)) }))

        assertEquals(ProbeResult.Corrupted, pdfOnly.probe(file, BookFormat.EPUB))
    }
}
