package com.simplebookreader.app.reader

import android.graphics.Bitmap
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.annotation.AnnotationFile
import com.simplebookreader.domain.annotation.PagePoint
import com.simplebookreader.domain.reading.ContentBounds
import com.simplebookreader.domain.reading.PixelSize
import com.simplebookreader.domain.reading.SearchHit
import com.simplebookreader.domain.reading.TextRange
import com.simplebookreader.domain.reading.TocEntry
import kotlinx.coroutines.flow.Flow
import java.io.Closeable

/** The pages of one open book, drawn on request. The real one is backed by the PDF engine. */
interface PageSource : Closeable {
    /**
     * Returns the page scaled to fit inside [box], or null when it cannot be drawn. With
     * [cropMargins] the empty margins are left out so the content fills the box. A [highlight] is a
     * found match on this page, marked like a highlighter pen.
     */
    suspend fun render(page: PageIndex, box: PixelSize, cropMargins: Boolean, highlight: TextRange?): Bitmap?

    /** The book's table of contents; empty when it has none. */
    suspend fun outline(): List<TocEntry<PageIndex>>

    /** The part of the page that [render] shows: the whole page, or its content when margins are cropped. */
    suspend fun partShown(page: PageIndex, cropMargins: Boolean): ContentBounds

    /** The boxes around the text between two points on the page, for marking it with a highlighter. */
    suspend fun textBoxesBetween(page: PageIndex, from: PagePoint, to: PagePoint): List<ContentBounds>

    /** The annotations kept inside this book's file. */
    val annotations: AnnotationFile

    /** Every place [query] appears, from the front of the book to the back, as it is found. */
    fun search(query: String): Flow<SearchHit<PageIndex>>
}
