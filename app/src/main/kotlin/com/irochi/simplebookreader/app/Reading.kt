package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.common.LocalBarsChoice
import com.irochi.simplebookreader.app.common.LocalFullScreenChoice
import com.irochi.simplebookreader.app.common.LocalOpenBooksChoice

/** What the reader is doing just now, from the choices in effect. */
@Composable
internal fun readingNow(book: Boolean): Reading {
    val bars = LocalBarsChoice.current?.shown != false
    val row = LocalOpenBooksChoice.current?.shown != false
    return Reading(book, bars, LocalFullScreenChoice.current?.on == true, row)
}

/**
 * What the reader is doing, as far as the row of open books cares: whether a [book] is on screen,
 * whether its [bars] are, whether the app has the whole screen, and whether the reader wants the
 * [row] over a book at all.
 */
internal class Reading(
    private val book: Boolean,
    private val bars: Boolean,
    private val fullScreen: Boolean,
    private val row: Boolean = true,
) {
    /**
     * The row of open books is on screen, in the library as over a book, unless the reader has
     * put the row away; and except when they have the whole screen for a book and have put its
     * bars away: then nothing but the page is left, and a tap on the middle of the page brings
     * everything back.
     */
    val showsOpenBooks: Boolean get() = row && !(book && fullScreen && !bars)

    /**
     * With the whole screen for a book the row comes and goes with the bars. There it floats
     * over the book, as the bars do, so that the book is not moved each time.
     */
    val openBooksFloat: Boolean get() = book && fullScreen

    /**
     * Whether the row stands above what is on screen just now, taking a line of the screen and
     * the room under the device's own bar at the top with it: it is shown, does not float, and
     * has [any] books in it.
     */
    fun rowAbove(any: Boolean): Boolean = showsOpenBooks && !openBooksFloat && any

    /** Whether the row is floating over the book just now: it floats there, is shown, and has [any] books in it. */
    fun floatingRow(any: Boolean): Boolean = openBooksFloat && showsOpenBooks && any
}
