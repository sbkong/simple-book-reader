package com.irochi.simplebookreader.app.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import com.irochi.simplebookreader.app.reader.PageSource
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The pages of the app's own sample book, drawn as a book's pages are: a cover, and then the
 * chapter set in pages of the shape of a paperback, with margins round the text. The settings
 * open it in the reader itself, so that what is chosen there is seen on a book and not on a
 * picture of one. No page bears a number: the bar below the book says where the reader is.
 */
internal class SamplePages(private val words: SampleWords) : PageSource {
    private val chapter = chapterLaidOut(words)
    private val sheets: List<IntRange> = sheetsOf(chapter)

    /** One thing is drawn at a time: what lays text out is not made to be used from two places at once. */
    private val drawing = Mutex()

    val pageCount: PageCount = PageCount(sheets.size + 1)

    override suspend fun render(page: PageIndex, box: PixelSize, cropMargins: Boolean, highlight: TextRange?): Bitmap? =
        withContext(Dispatchers.Default) {
            val part = if (cropMargins) TEXT_BLOCK else WHOLE_SHEET
            val scale = minOf(box.width / part.width(), box.height / part.height())
            val wide = (part.width() * scale).roundToInt().coerceAtLeast(1)
            val tall = (part.height() * scale).roundToInt().coerceAtLeast(1)
            val picture = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture)
            canvas.drawColor(Color.WHITE)
            canvas.scale(scale, scale)
            canvas.translate(-part.left, -part.top)
            val sheet = sheets.getOrNull(page.value - 1)
            drawing.withLock { if (page.value == 0) canvas.drawCover(words) else canvas.drawSheet(chapter, sheet) }
            picture
        }

    override suspend fun outline(): List<TocEntry<PageIndex>> = listOf(TocEntry(words.chapter, 0, PageIndex(1)))

    override suspend fun partShown(page: PageIndex, cropMargins: Boolean): ContentBounds =
        if (cropMargins) TEXT_PART else ContentBounds.WHOLE_PAGE

    /** The sample book's letters have no places that can be asked for, so no text is marked in it. */
    override suspend fun textBoxesBetween(
        page: PageIndex,
        from: PagePoint,
        to: PagePoint,
        through: List<PagePoint>,
    ): List<ContentBounds> = emptyList()

    override val annotations: AnnotationFile = NothingInTheFile

    override suspend fun signed(): Boolean = false

    override suspend fun pageShapes(cropMargins: Boolean): List<Float> {
        val part = if (cropMargins) TEXT_BLOCK else WHOLE_SHEET
        return List(pageCount.value) { part.height() / part.width() }
    }

    override suspend fun needsPassword(): Boolean = false

    override suspend fun unlock(password: String, forGood: Boolean): Boolean = true

    override fun search(query: String): Flow<SearchHit<PageIndex>> = emptyFlow()

    override fun close() = Unit
}

/** These [lines] of the [chapter], one sheet's, drawn in the text's block; nothing for a sheet there is not. */
private fun Canvas.drawSheet(chapter: StaticLayout, lines: IntRange?) {
    if (lines == null) return
    val from = chapter.getLineTop(lines.first).toFloat()
    val to = chapter.getLineBottom(lines.last).toFloat()
    translate(TEXT_BLOCK.left, TEXT_BLOCK.top - from)
    clipRect(0f, from, TEXT_BLOCK.width(), to)
    chapter.draw(this)
}

/** A file with no annotations of its own. */
private object NothingInTheFile : AnnotationFile {
    override suspend fun on(page: PageIndex): List<SavedAnnotation> = emptyList()

    override suspend fun hide(marks: Set<FileMark>) = Unit
}

/** The chapter as one column of text as wide as a sheet's text block: its name, then its passages. */
private fun chapterLaidOut(words: SampleWords): StaticLayout {
    val text = SpannableStringBuilder()
    text.append(words.chapter).append("\n\n")
    text.setSpan(StyleSpan(Typeface.BOLD), 0, words.chapter.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    text.setSpan(RelativeSizeSpan(CHAPTER_LARGER), 0, words.chapter.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    words.passages.forEach { passage ->
        val from = text.length
        text.append(passage).append("\n")
        // Each passage begins a little way in, as in a printed book.
        text.setSpan(LeadingMarginSpan.Standard(INDENT, 0), from, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    return StaticLayout.Builder.obtain(text, 0, text.length, inkOf(BODY_SIZE), TEXT_BLOCK.width().toInt())
        .setLineSpacing(0f, LINE_SPACING)
        .build()
}

/** The lines each sheet holds: as many as fit down the text block, from where the sheet before left off. */
private fun sheetsOf(chapter: StaticLayout): List<IntRange> {
    val sheets = mutableListOf<IntRange>()
    var first = 0
    for (line in 0 until chapter.lineCount) {
        val full = chapter.getLineBottom(line) - chapter.getLineTop(first) > TEXT_BLOCK.height()
        if (full && line > first) {
            sheets += first until line
            first = line
        }
    }
    if (first < chapter.lineCount) sheets += first until chapter.lineCount
    return sheets
}

/** The cover: the book's name large in the middle of the sheet, and under it who wrote it and what this is. */
private fun Canvas.drawCover(words: SampleWords) {
    val wide = TEXT_BLOCK.width().toInt()
    val lines = listOf(
        words.title to inkOf(TITLE_SIZE, bold = true),
        words.author to inkOf(AUTHOR_SIZE),
        words.note to inkOf(NOTE_SIZE),
    ).map { (said, ink) ->
        StaticLayout.Builder.obtain(said, 0, said.length, ink, wide).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
    }
    var down = TEXT_BLOCK.top + COVER_FROM
    lines.forEach { line ->
        save()
        translate(TEXT_BLOCK.left, down)
        line.draw(this)
        restore()
        down += line.height + COVER_BETWEEN
    }
}

private fun inkOf(size: Float, bold: Boolean = false) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
    color = INK
    textSize = size
    typeface = Typeface.create(Typeface.SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
}

// A sheet is measured in units of its own, and drawn as large as it is asked for.
private const val SHEET_WIDE = 420f
private const val SHEET_TALL = 594f
private const val MARGIN_LEFT = 60f
private const val MARGIN_TOP = 66f
private const val MARGIN_RIGHT = 60f
private const val MARGIN_BOTTOM = 66f
private val WHOLE_SHEET = RectF(0f, 0f, SHEET_WIDE, SHEET_TALL)
private val TEXT_BLOCK = RectF(MARGIN_LEFT, MARGIN_TOP, SHEET_WIDE - MARGIN_RIGHT, SHEET_TALL - MARGIN_BOTTOM)
private val TEXT_PART = ContentBounds(
    TEXT_BLOCK.left / SHEET_WIDE,
    TEXT_BLOCK.top / SHEET_TALL,
    TEXT_BLOCK.right / SHEET_WIDE,
    TEXT_BLOCK.bottom / SHEET_TALL,
)
private const val BODY_SIZE = 13.5f
private const val LINE_SPACING = 1.5f
private const val INDENT = 14
private const val CHAPTER_LARGER = 1.2f
private const val TITLE_SIZE = 34f
private const val AUTHOR_SIZE = 16f
private const val NOTE_SIZE = 11f
private const val COVER_FROM = 110f
private const val COVER_BETWEEN = 22f
private const val INK = 0xFF1A1A1A.toInt()
