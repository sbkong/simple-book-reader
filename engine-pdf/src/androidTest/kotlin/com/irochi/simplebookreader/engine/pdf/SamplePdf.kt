package com.irochi.simplebookreader.engine.pdf

import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import java.io.File

/** Test files, written into the app's private storage. */
object SamplePdf {
    const val PAGE_WIDTH = 400
    const val PAGE_HEIGHT = 600
    const val PASSWORD = "reader"

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** A PDF whose every page is white with one black square in the top-left corner area. */
    fun withPages(count: Int, name: String = "sample-$count.pdf"): File {
        val file = File(context.filesDir, name)
        val document = PdfDocument()
        val black = Paint().apply { color = Color.BLACK }
        repeat(count) { index ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create())
            page.canvas.drawRect(SQUARE_START, SQUARE_START, SQUARE_END, SQUARE_END, black)
            document.finishPage(page)
        }
        file.outputStream().use { document.writeTo(it) }
        document.close()
        return file
    }

    /** A PDF of completely empty pages. */
    fun blank(count: Int): File {
        val file = File(context.filesDir, "blank-$count.pdf")
        val document = PdfDocument()
        repeat(count) { index ->
            document.finishPage(document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()))
        }
        file.outputStream().use { document.writeTo(it) }
        document.close()
        return file
    }

    /** A PDF with one page per element of [pages]; each page shows its lines of text, one under another. */
    fun withText(pages: List<List<String>>, name: String = "text-${pages.size}.pdf"): File {
        val file = File(context.filesDir, name)
        val document = PdfDocument()
        val paint = Paint().apply {
            color = Color.BLACK
            textSize = TEXT_SIZE
        }
        pages.forEachIndexed { index, lines ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create())
            lines.forEachIndexed { line, text -> page.canvas.drawText(text, TEXT_LEFT, FIRST_LINE + line * LINE_STEP, paint) }
            document.finishPage(page)
        }
        file.outputStream().use { document.writeTo(it) }
        document.close()
        return file
    }

    fun garbage(): File = File(context.filesDir, "garbage.pdf").apply { writeText("this is not a pdf") }

    fun passwordProtected(): File = fromAssets("password-protected.pdf")

    /** A one-page PDF carrying a signature field. The signature does not verify; it is only there. */
    fun signed(): File = fromAssets("signed.pdf")

    private fun fromAssets(name: String): File {
        val file = File(context.filesDir, name)
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return file
    }

    const val TEXT_SIZE = 20f
    const val TEXT_LEFT = 40f
    const val FIRST_LINE = 100f
    const val LINE_STEP = 40f
    private const val SQUARE_START = 100f
    private const val SQUARE_END = 200f
}

/**
 * Changes the PDF at [path] the way an exported copy is written, and puts the copy in the file's
 * place: [added] are in it and [gone] are not. Tests use it to make a file that came with
 * annotations inside, as one from another app does. False when the file could not be written.
 */
internal suspend fun rewritten(
    path: String,
    password: String? = null,
    gone: Set<FileMark> = emptySet(),
    added: List<PageAnnotation> = emptyList(),
): Boolean {
    val copy = File("$path.copy")
    val written = PdfBook(path, password = password).use { it.annotations.copyTo(copy.path, gone, added) }
    return written && copy.renameTo(File(path))
}
