package com.irochi.simplebookreader.engine.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.reading.MOST_MATCHES
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.CropPlan
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Spacing
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.domain.reading.cropPlan
import com.irochi.simplebookreader.domain.reading.findMatches
import com.irochi.simplebookreader.domain.reading.fitInside
import com.irochi.simplebookreader.domain.reading.pagesToMeasure
import com.irochi.simplebookreader.domain.reading.snippetAround
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.Closeable

/**
 * Draws pages of one PDF file as bitmaps that fit a given box. The file is opened on first use.
 * Safe to close while a page is being drawn; a closed renderer draws nothing. The crop plan is
 * only touched while the file is in use, which keeps it to one caller at a time.
 */
class PdfPageRenderer internal constructor(
    private val file: OpenPdf,
    private val dispatcher: CoroutineDispatcher,
) : Closeable {
    private var cropPlan: CropPlan? = null

    /** Opens the file for drawing only. To annotate it as well, open a [PdfBook]. */
    constructor(path: String, dispatcher: CoroutineDispatcher = Dispatchers.Default) : this(OpenPdf(path), dispatcher)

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
            file.use { document ->
                document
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
        file.use { open -> open?.takeIf { page.value < it.pageCount.value }?.text(page).orEmpty() }
    }

    /**
     * Every place [query] appears, from the front of the book to the back, found page by page as the
     * flow is collected. Stops after [limit] matches.
     */
    fun search(
        query: String,
        limit: Int = MAX_HITS,
        spacing: Spacing = Spacing.AS_TYPED,
    ): Flow<SearchHit<PageIndex>> = flow {
        // No pages to look through for an empty search or a file that does not open.
        val pages = if (query.isBlank()) 0 else withContext(dispatcher) { file.use { it?.pageCount?.value ?: 0 } }
        val wanted = Wanted(query, spacing)
        emitUpTo(limit, pages) { page -> hitsIn(text(page), page, wanted) }
    }

    /** The part of the page that [render] shows: the whole page, or its content when margins are cropped. */
    suspend fun partShown(page: PageIndex, cropMargins: Boolean): ContentBounds = withContext(dispatcher) {
        file.use { open ->
            open?.takeIf { cropMargins && page.value < it.pageCount.value }?.let { cropOf(it, page) }
                ?: ContentBounds.WHOLE_PAGE
        }
    }

    /** The boxes around the text between two points on the page, for marking it with a highlighter. */
    suspend fun textBoxesBetween(page: PageIndex, from: PagePoint, to: PagePoint): List<ContentBounds> =
        withContext(dispatcher) {
            file.use { open ->
                open?.takeIf { page.value < it.pageCount.value }?.textBoxesBetween(page, from, to).orEmpty()
            }
        }

    /** The book's table of contents; empty when it has none or the file cannot be opened. */
    suspend fun outline(): List<TocEntry<PageIndex>> = withContext(dispatcher) {
        file.use { it?.outline().orEmpty() }
    }

    override fun close() = file.close()

    /**
     * How much taller for its width the usual text area of [page] is than the whole page. It is
     * what cropping keeps of a page that has nothing in its margins, known without measuring it.
     */
    internal fun usualShape(page: PageIndex): Float = file.use { open ->
        val part = open?.let { planFor(it).cropFor(page, own = null).padded(BREATHING_ROOM) }
        (part ?: ContentBounds.WHOLE_PAGE).let { it.height / it.width }
    }

    private fun cropOf(open: PdfiumDocument, page: PageIndex): ContentBounds =
        planFor(open).cropFor(page, open.contentBounds(page)).padded(BREATHING_ROOM)

    /** What the book's pages usually keep when cropped, measured once on a sample of them. */
    private fun planFor(open: PdfiumDocument): CropPlan = cropPlan ?: cropPlan(
        pagesToMeasure(open.pageCount, MEASURED_PAGES).associateWith { open.contentBounds(it) },
    ).also { cropPlan = it }

    private companion object {
        const val MEASURED_PAGES = 40
        const val MAX_HITS = MOST_MATCHES
        const val BREATHING_ROOM = 0.012f
    }
}

/** Emits what [hitsOn] finds page by page, from the first of [pages] on, until [limit] have been emitted. */
private suspend fun FlowCollector<SearchHit<PageIndex>>.emitUpTo(
    limit: Int,
    pages: Int,
    hitsOn: suspend (PageIndex) -> List<SearchHit<PageIndex>>,
) {
    var left = limit
    var index = 0
    while (left > 0 && index < pages) {
        val hits = hitsOn(PageIndex(index++)).take(left)
        emitAll(hits.asFlow())
        left -= hits.size
    }
}

/** What is searched for, and how its spaces count. */
private class Wanted(val words: String, val spacing: Spacing)

/** Every match on one page, each with the text around it. */
private fun hitsIn(text: String, page: PageIndex, wanted: Wanted): List<SearchHit<PageIndex>> =
    findMatches(text, wanted.words, wanted.spacing).map { match ->
        SearchHit(page, match, snippetAround(text, match, SNIPPET_AROUND))
    }

/** How many characters are shown on each side of a match. */
private const val SNIPPET_AROUND = 40

/** The picture of one page, or of the [part] of it that is kept, as large as fits inside [box]. */
private fun draw(open: PdfiumDocument, page: PageIndex, box: PixelSize, part: ContentBounds): Bitmap {
    val pageSize = open.pageSize(page)
    val size = fitInside(pageSize.width * part.width, pageSize.height * part.height, box)
    return Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        .also { open.render(page, it, part) }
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

private const val HIGHLIGHT_YELLOW = 0xFFFFEB3B.toInt()
