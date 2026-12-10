package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.BookExporter
import com.irochi.simplebookreader.app.annotate.ExportMessage
import com.irochi.simplebookreader.app.annotate.ExportOutcome
import com.irochi.simplebookreader.app.annotate.ExportParts
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.app.annotate.ExportTelling
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.NoteChanges
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
class BookExporterTest {
    private val scope = CoroutineScope(UnconfinedTestDispatcher())
    private val book = Book(BookId("b1"), "Notes", BookFormat.PDF, PageCount(3), 1L)
    private val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.5f, 0.5f), "mine")
    private val erased = FileMark(PageIndex(2), 0)
    private val target = "content://chosen/notes.pdf"
    private val steps = mutableListOf<String>()
    private val journal = InMemoryJournal()
    private val files = InMemoryBookFiles()
    private val outside = FakeOutsideFiles()
    private val asked = mutableListOf<NoteChanges>()
    private var engineWorks = true
    private var outcome: ExportOutcome? = null

    @TempDir
    lateinit var folder: File

    private val workshop get() = folder.resolve("exports")

    /** The engine is stood in for: it writes a file that says whose copy it is. */
    private fun exporter(
        files: InMemoryBookFiles = this.files,
        outside: FakeOutsideFiles = this.outside,
    ) = BookExporter(
        ExportParts(
            files = files,
            outside = outside,
            journalOf = { journal },
            writeCopy = { book, path, changes ->
                asked += changes
                steps += "copy written"
                if (engineWorks) File(path).writeText("a copy of ${book.title}")
                engineWorks
            },
            workshop = workshop,
        ),
        scope,
    )

    private fun request(signed: Boolean = false) = ExportRequest(book, signed) { scope.launch { steps += "settled" } }

    private fun export(with: BookExporter = exporter()) = with.export(request(), target) { outcome = it }

    @Test
    fun `a book nothing was drawn in goes out exactly as it is`() {
        export()

        assertEquals(ExportOutcome.AS_IT_WAS, outcome)
        assertEquals(listOf(target), files.copiedOut)
        assertEquals(listOf("settled"), steps, "no copy is put together")
        assertTrue(outside.written.isEmpty())
    }

    @Test
    fun `what the reader drew is written into a copy and the copy is what goes out`() {
        journal.kept[book.id] = listOf(note)
        journal.erased[book.id] = setOf(erased)

        export()

        assertEquals(ExportOutcome.WITH_NOTES, outcome)
        assertEquals(listOf(NoteChanges(setOf(erased), listOf(note))), asked)
        assertEquals("a copy of Notes", outside.written[target]?.decodeToString())
        assertTrue(files.copiedOut.isEmpty(), "the book's own file is not what is handed over")
        assertEquals(listOf("settled", "copy written"), steps, "everything drawn is written down first")
        assertEquals(emptyList<String>(), workshop.list().orEmpty().toList(), "the copy is not left lying about")
    }

    @Test
    fun `a book only erased from goes out as a copy without what was erased`() {
        journal.erased[book.id] = setOf(erased)

        export()

        assertEquals(ExportOutcome.WITH_NOTES, outcome)
        assertEquals(listOf(NoteChanges(setOf(erased), emptyList())), asked)
    }

    @Test
    fun `when the copy cannot be made the reader is told and nothing goes out`() {
        journal.kept[book.id] = listOf(note)
        engineWorks = false

        export()

        assertEquals(ExportOutcome.FAILED, outcome)
        assertTrue(outside.written.isEmpty())
        assertEquals(emptyList<String>(), workshop.list().orEmpty().toList())
    }

    @Test
    fun `a place that cannot be written is reported and the copy is cleared away`() {
        journal.kept[book.id] = listOf(note)

        export(exporter(outside = FakeOutsideFiles(writable = false)))

        assertEquals(ExportOutcome.FAILED, outcome)
        assertEquals(emptyList<String>(), workshop.list().orEmpty().toList())
    }

    @Test
    fun `a book that cannot be copied out as it is is reported too`() {
        export(exporter(files = InMemoryBookFiles(readable = false)))

        assertEquals(ExportOutcome.FAILED, outcome)
    }

    @Test
    fun `nothing is copied when the reader backs out of choosing a place or nothing was asked for`() {
        assertFalse(exporter().answered(request(), place = null) { steps += "done" })
        assertFalse(exporter().answered(null, place = target) { steps += "done" })
        assertEquals(emptyList<String>(), steps)

        assertTrue(exporter().answered(request(), place = target) { steps += "done" })
        assertEquals(listOf("settled", "done"), steps)
        assertEquals(listOf(target), files.copiedOut)
    }

    @Test
    fun `the reader is told that the copy is being made and then how it went`() {
        val told = mutableListOf<ExportMessage>()
        val telling = ExportTelling(exporter(), told::add)

        telling.answered(request(), target)
        val both = listOf(ExportMessage.DONE, ExportMessage.WORKING)
        assertEquals(both, told, "a small book is done before the telling returns")

        told.clear()
        telling.answered(request(), place = null)
        telling.answered(null, target)
        assertEquals(emptyList<ExportMessage>(), told, "nothing is said when nothing was begun")
    }

    @Test
    fun `a signed book that went out with notes written into it is said to be no longer validly signed`() {
        val told = mutableListOf<ExportMessage>()
        journal.kept[book.id] = listOf(note)

        ExportTelling(exporter(), told::add).answered(request(signed = true), target)

        assertEquals(ExportMessage.DONE_UNSIGNED, told.first())
        assertEquals(ExportMessage.DONE, ExportMessage.after(ExportOutcome.WITH_NOTES, signed = false))
        val untouched = ExportMessage.after(ExportOutcome.AS_IT_WAS, signed = true)
        assertEquals(ExportMessage.DONE, untouched, "untouched, still signed")
        assertEquals(ExportMessage.DONE, ExportMessage.after(ExportOutcome.AS_IT_WAS, signed = false))
        assertEquals(ExportMessage.FAILED, ExportMessage.after(ExportOutcome.FAILED, signed = true))
        assertEquals(ExportMessage.FAILED, ExportMessage.after(ExportOutcome.FAILED, signed = false))
    }

    @Test
    fun `each thing the reader is told has its own words`() {
        assertEquals(R.string.export_working, textOf(ExportMessage.WORKING))
        assertEquals(R.string.export_done, textOf(ExportMessage.DONE))
        assertEquals(R.string.export_done_unsigned, textOf(ExportMessage.DONE_UNSIGNED))
        assertEquals(R.string.export_failed, textOf(ExportMessage.FAILED))
    }
}
