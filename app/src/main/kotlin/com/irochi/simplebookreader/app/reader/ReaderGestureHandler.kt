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

    /**
     * One finger is dragging a page that fits the screen sideways and has come [dragged] pixels,
     * to the left when below 0: the pages may follow it part of the way into a turn.
     */
    fun pulled(dragged: Float) = Unit

    /** The fingers lifted without turning the page: pages that followed a finger fall back. */
    fun letGo() = Unit

    /** What a pen on the page is for just now. */
    fun pen(): PenOnPage = PenOnPage.TURNS

    /**
     * Notes how the page lies now and returns what puts it back so. Fingers that turn out to have
     * been the hand holding a pen, landed before the pen did, must leave the page as they found it.
     */
    fun kept(): () -> Unit = {}
}

/** What a pen on the page is for. */
enum class PenOnPage {
    /** Nothing of its own: it turns pages as a finger does. */
    TURNS,

    /** Touching the page with it begins annotating, so it turns nothing. */
    BEGINS,

    /** The reader keeps it for writing: on a page being read it does nothing, and fingers read on. */
    RESTS,

    /**
     * It is writing: it turns nothing, and neither does the hand that rests beside it. A finger
     * turns pages only when the pen has been away a while, and by a tap only when the tap is quick.
     */
    WRITES,
}
