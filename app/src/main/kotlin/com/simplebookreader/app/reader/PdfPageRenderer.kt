package com.simplebookreader.app.reader

import android.graphics.Bitmap
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.StoredBookFile
import com.simplebookreader.engine.pdf.PdfOpenResult
import com.simplebookreader.engine.pdf.PdfiumDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import kotlin.math.min
import kotlin.math.roundToInt

/** Draws pages of one stored PDF as bitmaps that fit a given box. Safe to close while a page is drawing. */
class PdfPageRenderer(private val file: StoredBookFile) : Closeable {
    private val lock = Any()
    private var document: PdfiumDocument? = null
    private var closed = false

    /** Returns the page scaled to fit inside the box, or null when it cannot be drawn. */
    suspend fun render(page: PageIndex, maxWidth: Int, maxHeight: Int): Bitmap? {
        if (maxWidth < 1 || maxHeight < 1) return null
        return withContext(Dispatchers.Default) {
            synchronized(lock) {
                openDocument()
                    ?.takeIf { page.value < it.pageCount.value }
                    ?.let { draw(it, page, maxWidth, maxHeight) }
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            closed = true
            document?.close()
            document = null
        }
    }

    private fun openDocument(): PdfiumDocument? {
        if (closed) return null
        return document ?: (PdfiumDocument.open(file.path) as? PdfOpenResult.Opened)?.document.also { document = it }
    }

    private fun draw(open: PdfiumDocument, page: PageIndex, maxWidth: Int, maxHeight: Int): Bitmap {
        val size = open.pageSize(page)
        val scale = min(maxWidth / size.width, maxHeight / size.height)
        val width = (size.width * scale).roundToInt().coerceAtLeast(1)
        val height = (size.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { open.render(page, it) }
    }
}
