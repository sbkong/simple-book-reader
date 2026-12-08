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
    fun `saving writes what is waiting into the file and then nothing is waiting`() = runTest {
        journal.replace(book, listOf(line, note))

        assertTrue(saveWaiting(book, journal, file))

        assertEquals(listOf(line, note), file.written)
        assertEquals(emptyList<PageAnnotation>(), journal.waiting(book))
    }

    @Test
    fun `when the file cannot be written everything keeps waiting`() = runTest {
        journal.replace(book, listOf(line))
        file.writable = false

        assertFalse(saveWaiting(book, journal, file))

        assertEquals(listOf(line), journal.waiting(book))
    }

    @Test
    fun `saving with nothing waiting does not touch the file`() = runTest {
        assertTrue(saveWaiting(book, journal, file))

        assertEquals(0, file.writes)
    }

    @Test
    fun `what already reached the file before a crash is not written a second time`() = runTest {
        // The file was written but the app died before the waiting list was cleared.
        journal.replace(book, listOf(line, note))
        file.saved += SavedAnnotation(0, nudged(line))

        assertTrue(saveWaiting(book, journal, file))

        assertEquals(listOf(note), file.written)
        assertEquals(emptyList<PageAnnotation>(), journal.waiting(book))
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
    fun `annotations are the same when they differ by less than can be seen`() {
        val moved = nudged(line)
        val farEnd = listOf(PagePoint(0.1f, 0.2f), PagePoint(0.5f, 0.4f))
        val elsewhere = line.copy(stroke = line.stroke.copy(points = farEnd))

        assertTrue(line.isSameAs(moved))
        assertFalse(line.isSameAs(elsewhere))
        assertFalse(line.isSameAs(line.copy(page = PageIndex(1))))
        assertFalse(line.isSameAs(line.copy(stroke = line.stroke.copy(color = InkColor(0xFF0000FF.toInt())))))
        assertTrue(note.isSameAs(note.copy(at = nudged(note.at))))
        assertFalse(note.isSameAs(note.copy(text = "other")))
        assertTrue(highlight.isSameAs(highlight))
        assertFalse(highlight.isSameAs(highlight.copy(boxes = highlight.boxes.take(1))))
        assertFalse(line.isSameAs(note))
    }

    private fun nudged(point: PagePoint) = PagePoint(point.x + 0.001f, point.y - 0.001f)

    private fun nudged(ink: PageAnnotation.Ink) =
        ink.copy(stroke = ink.stroke.copy(points = ink.stroke.points.map(::nudged)))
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
    val written = mutableListOf<PageAnnotation>()
    var writable = true
    var writes = 0

    override suspend fun on(page: PageIndex) = saved.filter { it.annotation.page == page }

    override suspend fun write(annotations: List<PageAnnotation>): Boolean {
        writes++
        if (writable) written += annotations
        return writable
    }

    override suspend fun erase(saved: SavedAnnotation) = this.saved.remove(saved)
}
