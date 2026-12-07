package com.simplebookreader.engine.pdf

import android.graphics.Bitmap
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.reading.ContentBounds
import com.simplebookreader.domain.reading.CropPlan
import com.simplebookreader.domain.reading.PixelSize
import com.simplebookreader.domain.reading.TocEntry
import com.simplebookreader.domain.reading.cropPlan
import com.simplebookreader.domain.reading.fitInside
import com.simplebookreader.domain.reading.pagesToMeasure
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
    private var cropPlan: CropPlan? = null

    /**
     * Returns the page scaled to fit inside [box], or null when it cannot be drawn. With
     * [cropMargins] the empty margins are left out so the content fills the box.
     */
    suspend fun render(page: PageIndex, box: PixelSize, cropMargins: Boolean = false): Bitmap? {
        if (box.width < 1 || box.height < 1) return null
        return withContext(dispatcher) {
            synchronized(lock) {
                openDocument()
                    ?.takeIf { page.value < it.pageCount.value }
                    ?.let { draw(it, page, box, if (cropMargins) cropOf(it, page) else ContentBounds.WHOLE_PAGE) }
            }
        }
    }

    /** The book's table of contents; empty when it has none or the file cannot be opened. */
    suspend fun outline(): List<TocEntry<PageIndex>> = withContext(dispatcher) {
        synchronized(lock) { openDocument()?.outline().orEmpty() }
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

    private fun draw(open: PdfiumDocument, page: PageIndex, box: PixelSize, part: ContentBounds): Bitmap {
        val pageSize = open.pageSize(page)
        val size = fitInside(pageSize.width * part.width, pageSize.height * part.height, box)
        return Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
            .also { open.render(page, it, part) }
    }

    /** The part of the page to keep. The book is measured once, from a sample of its pages. */
    private fun cropOf(open: PdfiumDocument, page: PageIndex): ContentBounds {
        val plan = cropPlan ?: cropPlan(
            pagesToMeasure(open.pageCount, MEASURED_PAGES).associateWith { open.contentBounds(it) },
        ).also { cropPlan = it }
        return plan.cropFor(page, open.contentBounds(page)).padded(BREATHING_ROOM)
    }

    private companion object {
        const val MEASURED_PAGES = 40
        const val BREATHING_ROOM = 0.012f
    }
}
