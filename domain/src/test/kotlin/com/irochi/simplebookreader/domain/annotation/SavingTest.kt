package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SavingTest {
    private val book = BookId("b1")
    private val red = InkColor(0xFFFF0000.toInt())
    private val line = PageAnnotation.Ink(
        PageIndex(0),
        Stroke(listOf(PagePoint(0.1f, 0.2f), PagePoint(0.5f, 0.25f)), red, 0.004f, PenKind.PEN),
    )
    private val marker = PageAnnotation.Ink(
        PageIndex(3),
        Stroke(listOf(PagePoint(0.3f, 0.3f)), InkColor(0x59FFEB3B), 0.02f, PenKind.HIGHLIGHTER),
    )
    private val highlight = PageAnnotation.Highlight(
        PageIndex(1),
        listOf(ContentBounds(0.1f, 0.1f, 0.6f, 0.13f), ContentBounds(0.1f, 0.13f, 0.4f, 0.16f)),
        InkColor(0x59FFEB3B),
    )
    private val note =
        PageAnnotation.Note(PageIndex(2), PagePoint(0.7f, 0.3f), "다시 볼 것 | with a bar; and\nanother line")

    private val journal = FakeJournal()
    private val file = FakeFile()

    @Test
    fun `every kind of annotation survives being written down and read back`() {
        listOf(line, marker, highlight, note).forEach { annotation ->
            assertEquals(annotation, decodeAnnotation(annotation.page, encodeAnnotation(annotation)))
        }
    }

    @Test
    fun `text that is not an annotation reads as nothing`() {
        assertNull(decodeAnnotation(PageIndex(0), ""))
        assertNull(decodeAnnotation(PageIndex(0), "X|whatever"))
        assertNull(decodeAnnotation(PageIndex(0), "I|not-a-number|0.004|PEN|0.1,0.2"))
        assertNull(decodeAnnotation(PageIndex(0), "I|-65536|0.004|PEN|5.0,0.2"))
        assertNull(decodeAnnotation(PageIndex(0), "H|-65536|0.5,0.1,0.2,0.3"))
    }

    @Test
    fun `everything in the file is listed from the first page to the last`() = runTest {
        file.saved += SavedAnnotation(0, note)
        file.saved += SavedAnnotation(0, line)
        file.saved += SavedAnnotation(1, highlight)

        val all = file.throughout(PageCount(4)).map { it.annotation }

        assertEquals(listOf(line, highlight, note), all)
    }

    @Test
    fun `an annotation in the file is known by its page and its place on that page`() {
        assertEquals(FileMark(PageIndex(2), 5), SavedAnnotation(5, note).mark)
        assertEquals(FileMark(PageIndex(0), 0), SavedAnnotation(0, line).mark)
    }

    @Test
    fun `a book nothing was drawn in and nothing erased from goes out as it is`() {
        assertTrue(NoteChanges(emptySet(), emptyList()).none)
    }

    @Test
    fun `a copy differs when something was drawn or something of the file's was erased`() {
        assertFalse(NoteChanges(emptySet(), listOf(line)).none, "something drawn")
        assertFalse(NoteChanges(setOf(FileMark(PageIndex(0), 0)), emptyList()).none, "something erased")
    }

    @Test
    fun `a journal that keeps no account of erased file annotations says none are erased`() = runTest {
        journal.hide(book, setOf(FileMark(PageIndex(0), 0)))

        assertEquals(emptySet<FileMark>(), journal.hidden(book))
    }
}

private class FakeJournal : AnnotationJournal {
    private val kept = mutableMapOf<BookId, List<PageAnnotation>>()
    override suspend fun waiting(book: BookId) = kept[book].orEmpty()

    override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) {
        kept[book] = waiting
    }
}

private class FakeFile : AnnotationFile {
    val saved = mutableListOf<SavedAnnotation>()

    override suspend fun on(page: PageIndex) = saved.filter { it.annotation.page == page }

    override suspend fun hide(marks: Set<FileMark>) = Unit
}
