package com.irochi.simplebookreader.engine.pdf

import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.library.BEFORE_PAGE_EDIT
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.PagesWritten
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** Puts blank pages into a PDF file, takes pages out of it and turns them on their side. */
class PdfPageEdits internal constructor(
    private val file: OpenPdf,
    private val dispatcher: CoroutineDispatcher,
) {
    /**
     * Makes [edit] in the file itself. The changed file is written beside it and swapped in, so a
     * failure leaves the file as it was; null says so. The file as it was is kept beside it, for
     * [putBackBeforePageEdit]. This open book has changed with it and is to be closed afterwards
     * and opened anew.
     */
    suspend fun rewrite(edit: PageEdit): PagesWritten? = withContext(dispatcher) {
        file.use { open -> open?.takeIf { edit.fits(it.pageCount) }?.let { rewritten(it, edit) } }
    }

    private fun rewritten(open: PdfiumDocument, edit: PageEdit): PagesWritten? {
        val shape = open.pageSize(edit.page).let { it.height / it.width }
        val temporary = File("${file.path}.editing")
        val swapped = open.make(edit) && open.saveTo(temporary.path) && swapIn(temporary, File(file.path))
        if (!swapped) temporary.delete()
        return if (swapped) PagesWritten(PageCount(open.pagesNow), shape) else null
    }
}

/**
 * Puts [changed] in the place of [original], which is kept beside it as it was. False leaves
 * [original] where it is.
 */
private fun swapIn(changed: File, original: File): Boolean {
    val before = File(original.path + BEFORE_PAGE_EDIT)
    before.delete()
    if (!original.renameTo(before)) return false
    val set = changed.renameTo(original)
    // The original set aside with nothing put in its place goes back where it was.
    if (!set && !before.renameTo(original)) android.util.Log.e("PdfPageEdits", "The book is left at ${before.name}")
    return set
}

/**
 * Puts the PDF at [path] back as it was before its pages were last changed. False when no copy
 * from before is kept, or it cannot be put back; the file is then as it is.
 */
suspend fun putBackBeforePageEdit(path: String, dispatcher: CoroutineDispatcher): Boolean = withContext(dispatcher) {
    val before = File(path + BEFORE_PAGE_EDIT)
    before.exists() && before.renameTo(File(path))
}

/** Makes [edit] in the open document. Nothing reaches a file until it is saved. False when PDFium will not. */
internal fun PdfiumDocument.make(edit: PageEdit): Boolean = locked { handle ->
    when (edit) {
        is PageEdit.AddBlank -> PdfiumPageNative.insertBlankPage(handle, edit.at.value, edit.page.value)
        is PageEdit.Remove -> PdfiumPageNative.deletePage(handle, edit.page.value)
        is PageEdit.Rotate -> PdfiumPageNative.rotatePage(handle, edit.page.value, if (edit.clockwise) 1 else -1)
    }
}

/** How many pages the open document has now: not what it was opened with once pages were put in or taken out. */
internal val PdfiumDocument.pagesNow: Int get() = locked(PdfiumNative::pageCount)

/** Raw PDFium calls that change a document's pages. Like [PdfiumNative], every call must hold that object's monitor. */
internal object PdfiumPageNative {
    init {
        System.loadLibrary("sbrpdf")
    }

    /** Puts a blank page the size of the page at [like] in at [at]. The file is not touched until it is saved. */
    @JvmStatic
    external fun insertBlankPage(handle: Long, at: Int, like: Int): Boolean

    @JvmStatic
    external fun deletePage(handle: Long, index: Int): Boolean

    /** Turns the page by [quarters] quarter turns the way a clock's hands go; the other way when negative. */
    @JvmStatic
    external fun rotatePage(handle: Long, index: Int, quarters: Int): Boolean
}
