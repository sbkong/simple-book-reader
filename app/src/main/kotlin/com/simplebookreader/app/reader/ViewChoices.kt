package com.simplebookreader.app.reader

import com.simplebookreader.domain.reading.PageFit
import com.simplebookreader.domain.reading.PageTurnDirection
import com.simplebookreader.domain.reading.ViewMode

/** What the reader can change about how a book is laid out. */
interface ViewChoices {
    fun show(mode: ViewMode)

    fun read(direction: PageTurnDirection)

    fun cropMargins(crop: Boolean)

    fun fit(fit: PageFit)
}
