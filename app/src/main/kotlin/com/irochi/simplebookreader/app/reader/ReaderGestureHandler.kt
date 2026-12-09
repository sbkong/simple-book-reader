package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.domain.reading.Pinch
import com.irochi.simplebookreader.domain.reading.Side

/** What the reader's fingers can ask of the page area. */
interface ReaderGestureHandler {
    /** Fingers moved: enlarge, shrink or drag what is on screen. */
    fun transform(pinch: Pinch)

    /** Go to whatever lies on that side of the screen. */
    fun turnToward(side: Side)

    /** True when the page is wider than the screen, so a sideways drag moves it instead of turning it. */
    fun pageIsWiderThanScreen(): Boolean

    /** One finger tapped the middle of the page, away from the sides that turn it. */
    fun tappedMiddle() = Unit
}
