package com.irochi.simplebookreader.app.reader

import androidx.compose.runtime.staticCompositionLocalOf
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.Zoom

/** What the reader can change about how a book is laid out. */
interface ViewChoices {
    fun show(mode: ViewMode)

    /** Changes the layout in a way that leaves the page being read where it is. */
    fun arrange(change: (ReadingLayout) -> ReadingLayout)

    fun read(direction: PageTurnDirection) = arrange { it.copy(direction = direction) }

    fun cropMargins(crop: Boolean) = arrange { it.copy(cropMargins = crop) }

    fun fit(fit: PageFit) = arrange { it.copy(fit = fit) }

    /** Locks [zoom] for the book, so every page is shown that way; null takes the lock off. */
    fun lock(zoom: Zoom?) = arrange { it.copy(lockedZoom = zoom) }

    /**
     * Lays the book out as [other] is laid out: as many pages on screen, turned the same way, with
     * or without margins, fitted alike. What is locked for this book stays its own.
     */
    fun lookLike(other: ReadingLayout) {
        show(other.mode)
        arrange { it.copy(direction = other.direction, cropMargins = other.cropMargins, fit = other.fit) }
    }
}

/**
 * A layout the settings show and change: how it is, what changes it, and how it [comes], which is
 * what it is taken back to and what a choice is measured against to say that it was changed.
 */
class LayoutChoice(val layout: ReadingLayout, val choices: ViewChoices, val comes: ReadingLayout = layout) {
    /** Whether it is laid out otherwise than it comes; a zoom locked is no part of that. */
    val changed: Boolean get() = layout.copy(lockedZoom = null) != comes.copy(lockedZoom = null)
}

/**
 * The layout the settings show and change: that of the book on screen, or where no paged book is
 * on screen the one for books that have none of their own. Null where neither can be chosen.
 */
val LocalLayoutChoice = staticCompositionLocalOf<LayoutChoice?> { null }

/**
 * The layout for books that have none of their own, with what changes it, wherever the reader
 * is: a book on screen offers its own as [LocalLayoutChoice], and this is still the one for all.
 * Null where it cannot be chosen.
 */
val LocalLayoutForAll = staticCompositionLocalOf<LayoutChoice?> { null }

/**
 * The paged book on screen, for the settings to show what is chosen on the book itself: where it
 * is being read, its pages, and what the reader has [drawn] on it up to now.
 */
class BookBeingRead(val reading: ReaderState.Reading, val pages: PageSource, val drawn: () -> List<PageAnnotation>)

/** Null where no paged book is on screen. */
val LocalBookBeingRead = staticCompositionLocalOf<BookBeingRead?> { null }
