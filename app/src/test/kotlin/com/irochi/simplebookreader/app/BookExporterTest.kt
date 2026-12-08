package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.BookExporter
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookExporterTest {
    private val scope = CoroutineScope(UnconfinedTestDispatcher())
    private val book = Book(BookId("b1"), "Notes", BookFormat.PDF, PageCount(3), 1L)
    private val steps = mutableListOf<String>()

    private fun exporter(files: InMemoryBookFiles) = BookExporter(files, scope)

    @Test
    fun `what is waiting is saved into the book before the book is copied out`() {
        val files = InMemoryBookFiles()
        var result: Boolean? = null

        exporter(files).export(book, "content://chosen/notes.pdf", saveFirst = { scope.launch { steps += "saved" } }) {
            steps += "copied to ${files.copiedOut.single()}"
            result = it
        }

        assertEquals(listOf("saved", "copied to content://chosen/notes.pdf"), steps)
        assertEquals(true, result)
    }

    @Test
    fun `nothing is copied when the reader backs out of choosing a place or nothing was asked for`() {
        val files = InMemoryBookFiles()
        val request = ExportRequest(book) { scope.launch { steps += "saved" } }

        exporter(files).answered(request, place = null) { steps += "done" }
        exporter(files).answered(null, place = "content://chosen") { steps += "done" }
        assertEquals(emptyList<String>(), steps)

        exporter(files).answered(request, place = "content://chosen") { steps += "done" }
        assertEquals(listOf("saved", "done"), steps)
        assertEquals(listOf("content://chosen"), files.copiedOut)
    }

    @Test
    fun `the reader is told whether the export worked`() {
        assertEquals(R.string.export_done, exportMessage(written = true))
        assertEquals(R.string.export_failed, exportMessage(written = false))
    }

    @Test
    fun `a place that cannot be written is reported`() {
        var result: Boolean? = null

        val unwritable = exporter(InMemoryBookFiles(readable = false))

        unwritable.export(book, "content://nowhere", { scope.launch { } }) { result = it }

        assertEquals(false, result)
    }
}
