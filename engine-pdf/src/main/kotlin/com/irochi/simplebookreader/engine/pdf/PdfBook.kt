package com.irochi.simplebookreader.engine.pdf

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File

/**
 * One PDF file, opened on first use and shared by everything that works on it, so what is written
 * into it is what is drawn. Safe to close while it is in use; afterwards it does nothing.
 */
internal class OpenPdf(val path: String) {
    private val lock = Any()
    private var document: PdfiumDocument? = null
    private var closed = false

    /** Runs [work] with the open document, or with null when the file cannot be opened or is closed. */
    fun <T> use(work: (PdfiumDocument?) -> T): T = synchronized(lock) { work(open()) }

    fun close() {
        synchronized(lock) {
            closed = true
            document?.close()
            document = null
        }
    }

    private fun open(): PdfiumDocument? {
        if (closed) return null
        return document ?: (PdfiumDocument.open(path) as? PdfOpenResult.Opened)?.document.also { document = it }
    }
}

/** A PDF open for reading and annotating. Close it when done. */
class PdfBook(path: String, dispatcher: CoroutineDispatcher = Dispatchers.Default) : Closeable {
    private val file = OpenPdf(path)

    /** Draws, measures and searches the pages. */
    val pages = PdfPageRenderer(file, dispatcher)

    /** Reads and writes the annotations kept inside the file. */
    val annotations = PdfAnnotations(file, dispatcher)

    override fun close() = file.close()
}

/** The pen lines, highlights and notes kept inside a PDF file. */
class PdfAnnotations internal constructor(
    private val file: OpenPdf,
    private val dispatcher: CoroutineDispatcher,
) : AnnotationFile {
    /** What is on the page, in the file's order. Empty when the file cannot be opened. */
    override suspend fun on(page: PageIndex): List<SavedAnnotation> = withContext(dispatcher) {
        file.use { open -> open?.takeIf { page.value < it.pageCount.value }?.annotations(page).orEmpty() }
    }

    /** Puts the annotations into the file. True when every one was added and the file was saved. */
    override suspend fun write(annotations: List<PageAnnotation>): Boolean = withContext(dispatcher) {
        file.use { open -> open != null && annotations.all(open::add) && saveInPlace(open) }
    }

    /** Whether the file is digitally signed, so that saving anything into it makes the signature invalid. */
    suspend fun signed(): Boolean = withContext(dispatcher) { file.use { open -> open?.isSigned == true } }

    /** Takes an annotation out of the file. True when it was removed and the file was saved. */
    override suspend fun erase(saved: SavedAnnotation): Boolean = withContext(dispatcher) {
        file.use { open -> open != null && open.remove(saved) && saveInPlace(open) }
    }

    /**
     * Writes to a temporary file and then swaps it in, so the book is never left half written:
     * if saving fails or the app dies midway, the file is as it was.
     */
    private fun saveInPlace(open: PdfiumDocument): Boolean {
        val temporary = File("${file.path}.saving")
        val saved = open.saveTo(temporary.path) && temporary.renameTo(File(file.path))
        if (!saved) temporary.delete()
        return saved
    }
}
