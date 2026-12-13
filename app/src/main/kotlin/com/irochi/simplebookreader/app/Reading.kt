package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.common.LocalBarsChoice
import com.irochi.simplebookreader.app.common.LocalFullScreenChoice

/** What the reader is doing just now, from the choices in effect. */
@Composable
internal fun readingNow(book: Boolean): Reading {
    val bars = LocalBarsChoice.current?.shown != false
    return Reading(book, bars, LocalFullScreenChoice.current?.on == true)
}

/**
 * What the reader is doing, as far as the row of open books cares: whether a [book] is on screen,
 * whether its [bars] are, and whether the app has the whole screen.
 */
internal class Reading(private val book: Boolean, private val bars: Boolean, private val fullScreen: Boolean) {
    /**
     * The row of open books is on screen, except when the reader has the whole screen for a book
     * and has put its bars away: then nothing but the page is left. A tap on the middle of the
     * page brings everything back.
     */
    val showsOpenBooks: Boolean get() = !(book && fullScreen && !bars)

    /**
     * With the whole screen for a book the row comes and goes with the bars. There it floats
     * over the book, as the bars do, so that the book is not moved each time.
     */
    val openBooksFloat: Boolean get() = book && fullScreen

    /** Whether the row is floating over the book just now: it floats there, is shown, and has [any] books in it. */
    fun floatingRow(any: Boolean): Boolean = openBooksFloat && showsOpenBooks && any
}
