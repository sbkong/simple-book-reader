package com.simplebookreader.app.epub

import android.view.View
import com.simplebookreader.domain.reading.EpubLocation
import com.simplebookreader.domain.reading.EpubTypography
import com.simplebookreader.domain.reading.SearchHit
import com.simplebookreader.domain.reading.TocEntry
import kotlinx.coroutines.flow.Flow
import java.io.Closeable

/**
 * One EPUB open for reading. The real one is backed by the EPUB engine, which draws the pages and
 * handles page turning itself; tests use a fake.
 */
interface EpubSession : Closeable {
    /** Where the reader is now, and every later place. */
    val location: Flow<EpubLocation>

    /** Puts the book's pages into [container], which must already be on screen. */
    fun show(container: View, typography: EpubTypography)

    /** Takes the pages off the screen. The book stays open and comes back at the same place. */
    fun hide()

    fun apply(typography: EpubTypography)

    /** The book's table of contents. Each target can be given to [goTo]. */
    fun tableOfContents(): List<TocEntry<String>>

    fun goTo(target: String)

    /** Every place [query] appears, from the front of the book to the back, as it is found. */
    fun search(query: String): Flow<SearchHit<EpubLocation>>

    /** Goes to a place from [search] and marks the found words there. */
    fun showFound(place: EpubLocation)

    /** Jumps to a place the reader was at before, such as a bookmark. */
    fun returnTo(place: EpubLocation)
}
