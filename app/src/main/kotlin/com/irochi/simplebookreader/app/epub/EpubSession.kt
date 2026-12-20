package com.irochi.simplebookreader.app.epub

import android.view.View
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.annotation.SharedBook
import com.irochi.simplebookreader.domain.annotation.SharedBookmark
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.OpenPages
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TocEntry
import java.io.Closeable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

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

    /** Whether the pages are light, dark or sepia. It can be set before the pages are on screen. */
    var paper: Paper

    /** The book's table of contents. Each target can be given to [goTo]. */
    fun tableOfContents(): List<TocEntry<String>>

    fun goTo(target: String)

    /** Searching the book and looking at what was found. */
    val finding: EpubFinding

    /** Goes to the place that is [progress] of the way through the whole book, from 0 to 1. */
    fun goToProgress(progress: Float)

    /** Jumps to a place the reader was at before, such as a bookmark. */
    fun returnTo(place: EpubLocation)

    /** Words the reader selected and chose to highlight or write a note about. */
    val marked: Flow<MarkedText>

    /** The id of a highlight the reader tapped. */
    val tapped: Flow<String>

    /** Each tap on the middle of the page, away from the sides that turn it. */
    val middleTaps: Flow<Unit>

    /** What the reader's hand asks of the pages themselves: a tap at a side. */
    val asks: Flow<PageAsk> get() = emptyFlow()

    /**
     * Each time the pages are sent to another place of the book, told before they go: what lies
     * over them where they are is not to stay over the place they come to.
     */
    val leaving: Flow<Unit> get() = emptyFlow()

    /**
     * Has the screen show the pages as they are now: after pictures were taken of them while
     * they turned, it may still show them as they were.
     */
    val shownAnew: () -> Unit get() = {}

    /** Turns to the pages lying toward [toward], at once. False when there are none that way. */
    fun turn(toward: Side): Boolean = false

    /** How the book lies open on screen: at one page or two, and which way it goes on. */
    val openPages: OpenPages get() = OpenPages()

    /** Draws these highlights over the text, replacing the ones drawn before. */
    fun show(highlights: List<EpubHighlight>)

    /** The lines drawn by hand on the pages: drawing them, and finding letters and lines under a finger. */
    val ink: InkPages get() = NoInkPages

    /** Turns this book's highlights into the form other readers exchange, and back. */
    val sharing: EpubSharing
}

/** Searching one open EPUB and looking at the matches. */
interface EpubFinding {
    /** Every place [query] appears, from the front of the book to the back, as it is found. */
    fun search(query: String): Flow<SearchHit<EpubLocation>>

    /** Goes to a place from [search] and marks the found words there. */
    fun showFound(place: EpubLocation)

    /** Takes the mark off the words [showFound] marked. */
    fun clearFound()
}

/** What is needed to exchange one book's highlights with other EPUB readers. */
interface EpubSharing {
    /** What an annotation file should say about the book. */
    fun about(): SharedBook

    /** Null when the highlight's place can no longer be read. */
    fun shared(highlight: EpubHighlight): SharedHighlight?

    /** Null when the book has no file the highlight could be in. */
    fun received(shared: SharedHighlight): EpubHighlight?

    /** Null when the bookmark is not a readable place in this book. */
    suspend fun shared(bookmark: Bookmark): SharedBookmark?

    /** Where the bookmark is in this book, or null when the book has no such file. */
    fun placeOf(shared: SharedBookmark): EpubLocation?
}
