package com.irochi.simplebookreader.engine.pdf

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import java.io.Closeable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * One PDF file, opened on first use and shared by everything that works on it, so what is written
 * into it is what is drawn. Safe to close while it is in use; afterwards it does nothing.
 */
internal class OpenPdf(val path: String, private var password: String? = null) {
    private val lock = Any()
    private var document: PdfiumDocument? = null
    private var closed = false
    private var askedForPassword = false
    private var hidden: Set<FileMark> = emptySet()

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

    /** What is hidden now. Each mark stays hidden however often the file is opened anew. */
    fun hidden(): Set<FileMark> = synchronized(lock) { hidden }

    /** Hides these annotations and shows again the ones hidden before that are not among them. */
    fun hide(marks: Set<FileMark>) {
        synchronized(lock) {
            val open = document
            if (open != null) {
                (hidden - marks).forEach { open.setHidden(it, hidden = false) }
                (marks - hidden).forEach { open.setHidden(it, hidden = true) }
            }
            hidden = marks
        }
    }

    private fun open(): PdfiumDocument? {
        if (closed) return null
        return document ?: when (val result = PdfiumDocument.open(path, password)) {
            is PdfOpenResult.Opened -> result.document.also { fresh ->
                document = fresh
                hidden.forEach { fresh.setHidden(it, hidden = true) }
            }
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

    /** Puts in, takes out and turns the pages of the file itself. */
    val pageEdits = PdfPageEdits(file, dispatcher)

    override fun close() = file.close()
}

/**
 * The pen lines, highlights and notes kept inside a PDF file. Reading a book only looks at them
 * and hides some; the file is never written to. [copyTo] makes a changed copy to hand out.
 */
class PdfAnnotations internal constructor(
    private val file: OpenPdf,
    private val dispatcher: CoroutineDispatcher,
) : AnnotationFile {
    /** What is on the page and not hidden, in the file's order. Empty when the file cannot be opened. */
    override suspend fun on(page: PageIndex): List<SavedAnnotation> = withContext(dispatcher) {
        val hidden = file.hidden()
        file.use { open -> open?.takeIf { page.value < it.pageCount.value }?.annotations(page).orEmpty() }
            .filterNot { it.mark in hidden }
    }

    /** Stops drawing and listing these. The file itself is left as it is. */
    override suspend fun hide(marks: Set<FileMark>) = withContext(dispatcher) { file.hide(marks) }

    /**
     * Writes a copy of the file to [target] in which [gone] are taken out and [added] put in. True
     * when all of it was done. The file itself is not changed; this open book is, so it is to be
     * closed afterwards and not read from again.
     */
    suspend fun copyTo(target: String, gone: Set<FileMark>, added: List<PageAnnotation>): Boolean =
        withContext(dispatcher) {
            file.use { open -> open != null && open.removeAll(gone) && added.all(open::add) && open.saveTo(target) }
        }

    /** Whether the file is digitally signed. A copy with annotations written into it is no longer validly signed. */
    suspend fun signed(): Boolean = withContext(dispatcher) { file.use { open -> open?.isSigned == true } }
}

/**
 * Removes the marked annotations. On each page the later ones go first, since taking one out
 * moves the ones after it up.
 */
private fun PdfiumDocument.removeAll(gone: Set<FileMark>): Boolean =
    gone.sortedWith(compareBy<FileMark> { it.page.value }.thenByDescending { it.index })
        .all { mark -> remove(SavedAnnotation(mark.index, PageAnnotation.Note(mark.page, ORIGIN, ""))) }

private val ORIGIN = PagePoint(0f, 0f)
