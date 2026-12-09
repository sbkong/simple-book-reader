package com.irochi.simplebookreader.app.reader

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
}
