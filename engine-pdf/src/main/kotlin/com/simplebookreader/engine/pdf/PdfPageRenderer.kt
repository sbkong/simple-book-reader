package com.simplebookreader.engine.pdf

import android.graphics.Bitmap
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.reading.PixelSize
import com.simplebookreader.domain.reading.fitInside
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable

/**
 * Draws pages of one PDF file as bitmaps that fit a given box. The file is opened on first use.
 * Safe to close while a page is being drawn; a closed renderer draws nothing.
 */
class PdfPageRenderer(
    private val path: String,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Closeable {
    private val lock = Any()
    private var document: PdfiumDocument? = null
    private var closed = false

    /** Returns the page scaled to fit inside [box], or null when it cannot be drawn. */
    suspend fun render(page: PageIndex, box: PixelSize): Bitmap? {
        if (box.width < 1 || box.height < 1) return null
        return withContext(dispatcher) {
            synchronized(lock) {
                openDocument()
                    ?.takeIf { page.value < it.pageCount.value }
                    ?.let { draw(it, page, box) }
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
        return document ?: (PdfiumDocument.open(path) as? PdfOpenResult.Opened)?.document.also { document = it }
    }

    private fun draw(open: PdfiumDocument, page: PageIndex, box: PixelSize): Bitmap {
        val pageSize = open.pageSize(page)
        val size = fitInside(pageSize.width, pageSize.height, box)
        return Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).also { open.render(page, it) }
    }
}
