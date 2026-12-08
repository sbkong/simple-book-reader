package com.irochi.simplebookreader.engine.pdf

import android.graphics.Bitmap
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import java.io.Closeable
import kotlin.math.roundToInt

/** The size of a page in PDF points (1/72 inch). */
data class PageSize(val width: Float, val height: Float)

sealed interface PdfOpenResult {
    data class Opened(val document: PdfiumDocument) : PdfOpenResult

    data object PasswordProtected : PdfOpenResult

    data object Corrupted : PdfOpenResult
}

/** An open PDF. Close it when done; using it after closing is a programming error. */
class PdfiumDocument private constructor(private var handle: Long, val pageCount: PageCount) : Closeable {

    fun pageSize(page: PageIndex): PageSize = withOpenDocument(page) { openHandle ->
        val size = FloatArray(2)
        val measured = PdfiumNative.pageSize(openHandle, page.value, size)
        check(measured) { "PDFium could not measure page ${page.pageNumber}" }
        PageSize(size[0], size[1])
    }

    /**
     * Draws the [part] of the page, with its annotations, stretched to fill [bitmap] on a white
     * background. By default the part is the whole page.
     */
    fun render(page: PageIndex, bitmap: Bitmap, part: ContentBounds = ContentBounds.WHOLE_PAGE) {
        require(bitmap.config == Bitmap.Config.ARGB_8888) { "The bitmap must be ARGB_8888" }
        val pageWidth = (bitmap.width / part.width).roundToInt()
        val pageHeight = (bitmap.height / part.height).roundToInt()
        val startX = -(part.left * pageWidth).roundToInt()
        val startY = -(part.top * pageHeight).roundToInt()
        withOpenDocument(page) { openHandle ->
            val layout = intArrayOf(startX, startY, pageWidth, pageHeight)
            val drawn = PdfiumNative.render(openHandle, page.value, bitmap, layout)
            check(drawn) { "PDFium could not draw page ${page.pageNumber}" }
        }
    }

    /** The box around everything printed on the page, or null when the page is blank. */
    fun contentBounds(page: PageIndex): ContentBounds? = withOpenDocument(page) { openHandle ->
        val edges = FloatArray(EDGES)
        if (PdfiumNative.contentBounds(openHandle, page.value, edges)) {
            ContentBounds(edges[0], edges[1], edges[2], edges[EDGES - 1])
        } else {
            null
        }
    }

    /** The text on the page, or nothing when it has none. Positions in it can be given to [textBoxes]. */
    fun text(page: PageIndex): String = withOpenDocument(page) { PdfiumTextNative.pageText(it, page.value).orEmpty() }

    /** Where the characters of [range] in the page's [text] are drawn, as parts of the page. */
    fun textBoxes(page: PageIndex, range: TextRange): List<ContentBounds> = withOpenDocument(page) { openHandle ->
        PdfiumTextNative.textBoxes(openHandle, page.value, range.start, range.length).toList()
            .chunked(EDGES)
            .mapNotNull(::boxOrNull)
    }

    /** A box from four edges, kept on the page; null for a box with no area. */
    private fun boxOrNull(edges: List<Float>): ContentBounds? {
        val left = edges[0].coerceAtLeast(0f)
        val top = edges[1].coerceAtLeast(0f)
        val right = edges[2].coerceAtMost(1f)
        val bottom = edges[EDGES - 1].coerceAtMost(1f)
        return if (left < right && top < bottom) ContentBounds(left, top, right, bottom) else null
    }

    /** The document's table of contents in reading order; empty when it has none. */
    fun outline(): List<TocEntry<PageIndex>> = synchronized(PdfiumNative) {
        check(handle != CLOSED) { "The document is closed" }
        val entries = mutableListOf<TocEntry<PageIndex>>()
        PdfiumNative.outline(handle) { title, depth, page ->
            entries += TocEntry(title, depth, page.takeIf { it in 0 until pageCount.value }?.let(::PageIndex))
        }
        entries
    }

    override fun close() {
        synchronized(PdfiumNative) {
            if (handle != CLOSED) {
                PdfiumNative.close(handle)
                handle = CLOSED
            }
        }
    }

    /** Runs [block] with the native handle while no other PDFium call can run. */
    internal fun <T> locked(block: (Long) -> T): T = synchronized(PdfiumNative) {
        check(handle != CLOSED) { "The document is closed" }
        block(handle)
    }

    private fun <T> withOpenDocument(page: PageIndex, block: (Long) -> T): T {
        require(page.value < pageCount.value) {
            "There is no page ${page.pageNumber}; the document has ${pageCount.value}"
        }
        return synchronized(PdfiumNative) {
            check(handle != CLOSED) { "The document is closed" }
            block(handle)
        }
    }

    companion object {
        private const val CLOSED = 0L
        private const val EDGES = 4

        fun open(path: String, password: String? = null): PdfOpenResult = synchronized(PdfiumNative) {
            val handle = PdfiumNative.open(path, password)
            when {
                handle != CLOSED -> opened(handle)
                PdfiumNative.lastOpenNeededPassword() -> PdfOpenResult.PasswordProtected
                else -> PdfOpenResult.Corrupted
            }
        }

        private fun opened(handle: Long): PdfOpenResult {
            val pages = PdfiumNative.pageCount(handle)
            if (pages < 1) {
                PdfiumNative.close(handle)
                return PdfOpenResult.Corrupted
            }
            return PdfOpenResult.Opened(PdfiumDocument(handle, PageCount(pages)))
        }
    }
}
