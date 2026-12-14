package com.irochi.simplebookreader.app.reader

import android.graphics.Bitmap
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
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
    suspend fun textBoxesBetween(
        page: PageIndex,
        from: PagePoint,
        to: PagePoint,
        /** The points a line passed on its way: it marks from the first letter it met to the last. */
        through: List<PagePoint> = emptyList(),
    ): List<ContentBounds>

    /** The annotations kept inside this book's file. */
    val annotations: AnnotationFile

    /** Whether the book is digitally signed, so that saving annotations into it makes the signature invalid. */
    suspend fun signed(): Boolean

    /**
     * How tall each page is for its width as it is shown, whole or with [cropMargins], in reading
     * order and known without drawing the pages. Empty when it cannot be told; a page then takes
     * the shape of ordinary paper until it is drawn.
     */
    suspend fun pageShapes(cropMargins: Boolean): List<Float>

    /** Whether the book stays shut until [unlock] is given its password. */
    suspend fun needsPassword(): Boolean

    /**
     * Opens a protected book. False when the password is wrong. With [forGood] the protection is
     * taken off the library's copy as well, so the password is never asked for again.
     */
    suspend fun unlock(password: String, forGood: Boolean): Boolean

    /** Every place [query] appears, from the front of the book to the back, as it is found. */
    fun search(query: String): Flow<SearchHit<PageIndex>>
}
