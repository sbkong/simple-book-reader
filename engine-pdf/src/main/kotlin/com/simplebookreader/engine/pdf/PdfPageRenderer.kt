package com.simplebookreader.engine.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.reading.ContentBounds
import com.simplebookreader.domain.reading.CropPlan
import com.simplebookreader.domain.reading.PixelSize
import com.simplebookreader.domain.reading.SearchHit
import com.simplebookreader.domain.reading.TextRange
import com.simplebookreader.domain.reading.TocEntry
import com.simplebookreader.domain.reading.cropPlan
import com.simplebookreader.domain.reading.findMatches
import com.simplebookreader.domain.reading.fitInside
import com.simplebookreader.domain.reading.pagesToMeasure
import com.simplebookreader.domain.reading.snippetAround
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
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
     * [cropMargins] the empty margins are left out so the content fills the box. A [highlight] is a
     * range of the page's [text], marked the way a highlighter pen would.
     */
    suspend fun render(
        page: PageIndex,
        box: PixelSize,
        cropMargins: Boolean = false,
        highlight: TextRange? = null,
    ): Bitmap? {
        if (box.width < 1 || box.height < 1) return null
        return withContext(dispatcher) {
            synchronized(lock) {
                openDocument()
                    ?.takeIf { page.value < it.pageCount.value }
                    ?.let { open ->
                        val part = if (cropMargins) cropOf(open, page) else ContentBounds.WHOLE_PAGE
                        draw(open, page, box, part).also { picture ->
                            if (highlight != null) mark(picture, part, open.textBoxes(page, highlight))
                        }
                    }
            }
        }
    }

    /** The text on a page; empty when the page has none or cannot be read. */
    suspend fun text(page: PageIndex): String = withContext(dispatcher) {
        synchronized(lock) { openDocument()?.takeIf { page.value < it.pageCount.value }?.text(page).orEmpty() }
    }

    /**
     * Every place [query] appears, from the front of the book to the back, found page by page as the
     * flow is collected. Stops after [limit] matches.
     */
    fun search(query: String, limit: Int = MAX_HITS): Flow<SearchHit<PageIndex>> = flow {
        if (query.isBlank()) return@flow
        val pages = withContext(dispatcher) { synchronized(lock) { openDocument()?.pageCount?.value ?: 0 } }
        var found = 0
        for (index in 0 until pages) {
            val page = PageIndex(index)
            val text = text(page)
            for (match in findMatches(text, query)) {
                if (found++ >= limit) return@flow
                emit(SearchHit(page, match, snippetAround(text, match, SNIPPET_CONTEXT)))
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

    /** Colours the boxes like a highlighter: paper turns yellow, ink stays dark. */
    private fun mark(picture: Bitmap, part: ContentBounds, boxes: List<ContentBounds>) {
        val canvas = Canvas(picture)
        val pen = Paint().apply {
            color = HIGHLIGHT_YELLOW
            xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        }
        boxes.forEach { box ->
            canvas.drawRect(
                (box.left - part.left) / part.width * picture.width,
                (box.top - part.top) / part.height * picture.height,
                (box.right - part.left) / part.width * picture.width,
                (box.bottom - part.top) / part.height * picture.height,
                pen,
            )
        }
    }

    private companion object {
        const val MEASURED_PAGES = 40
        const val MAX_HITS = 500
        const val SNIPPET_CONTEXT = 40
        const val HIGHLIGHT_YELLOW = 0xFFFFEB3B.toInt()
        const val BREATHING_ROOM = 0.012f
    }
}
