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
internal class OpenPdf(val path: String, private var password: String? = null) {
    private val lock = Any()
    private var document: PdfiumDocument? = null
    private var closed = false
    private var askedForPassword = false

    /** Runs [work] with the open document, or with null when the file cannot be opened or is closed. */
    fun <T> use(work: (PdfiumDocument?) -> T): T = synchronized(lock) { work(open()) }

    fun close() {
        synchronized(lock) {
            closed = true
            document?.close()
            document = null
        }
    }

    /** Whether the file stays shut until [unlock] is given its password. */
    fun needsPassword(): Boolean = synchronized(lock) { open() == null && askedForPassword }

    /** Opens the file with [key] and keeps using it. False when it does not open the file. */
    fun unlock(key: String): Boolean = synchronized(lock) {
        password = key
        open() != null
    }

    private fun open(): PdfiumDocument? {
        if (closed) return null
        return document ?: when (val result = PdfiumDocument.open(path, password)) {
            is PdfOpenResult.Opened -> result.document.also { document = it }
            PdfOpenResult.PasswordProtected -> null.also { askedForPassword = true }
            PdfOpenResult.Corrupted -> null
        }
    }
}

/**
 * A PDF open for reading and annotating. Close it when done. A file that opens only with a
 * password is given it as [password], or later through [unlock]; the password lives only as long
 * as this object.
 */
class PdfBook(
    path: String,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    password: String? = null,
) : Closeable {
    private val file = OpenPdf(path, password)

    /**
     * How tall each page is for its width, in reading order, as it is shown: whole, or with its
     * margins cropped. No page is drawn for it, so it is quick even for a long book. With margins
     * cropped it is the shape of the book's usual text area, which a page with something in its
     * margin can exceed a little. Empty when the file cannot be opened.
     */
    suspend fun pageShapes(cropMargins: Boolean = false): List<Float> = withContext(dispatcher) {
        val whole = file.use { open ->
            (0 until (open?.pageCount?.value ?: 0)).map { index ->
                checkNotNull(open).pageSize(PageIndex(index)).let { it.height / it.width }
            }
        }
        if (cropMargins) whole.mapIndexed { index, shape -> shape * pages.usualShape(PageIndex(index)) } else whole
    }

    /** Whether nothing can be read until [unlock] is given the file's password. */
    suspend fun needsPassword(): Boolean = withContext(dispatcher) { file.needsPassword() }

    /** Opens the file with its password. False when the password is wrong. */
    suspend fun unlock(password: String): Boolean = withContext(dispatcher) { file.unlock(password) }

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
