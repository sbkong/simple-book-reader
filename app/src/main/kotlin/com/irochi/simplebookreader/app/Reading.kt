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
     * The row of open books is on screen, except over a book when the reader has put the row
     * away, or has the whole screen for the book and has put its bars away: then nothing but the
     * page is left, and a tap on the middle of the page brings everything back. The library has
     * the row whatever was chosen: it is the way back to the open books.
     */
    val showsOpenBooks: Boolean get() = !book || (row && (bars || !fullScreen))

    /**
     * With the whole screen for a book the row comes and goes with the bars. There it floats
     * over the book, as the bars do, so that the book is not moved each time.
     */
    val openBooksFloat: Boolean get() = book && fullScreen

    /** Whether the row is floating over the book just now: it floats there, is shown, and has [any] books in it. */
    fun floatingRow(any: Boolean): Boolean = openBooksFloat && showsOpenBooks && any
}
