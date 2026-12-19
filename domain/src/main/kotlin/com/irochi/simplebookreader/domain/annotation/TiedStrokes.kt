package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.flow.Flow

/** Remembers the strokes drawn by hand in each EPUB. */
interface TiedStrokes {
    /** The book's strokes in the order they were drawn, and every later change. */
    fun of(book: BookId): Flow<List<TiedStroke>>

    /** In one step: the strokes with the ids in [gone] are forgotten, and the [fresh] ones are kept. */
    suspend fun change(book: BookId, gone: Set<String>, fresh: List<TiedStroke>)
}

/**
 * How an EPUB's page lies on screen just now, in pixels: how far it is scrolled, how large the
 * screen and the text are, and how wide everything is. While none of it differs, letters stand
 * where they stood.
 */
data class PageLying(
    val scrolled: Float,
    val width: Float,
    val height: Float,
    val textSize: Float,
    val wholeWidth: Float,
)

/**
 * Where letters kept from before stand on screen just now, in the order they were asked for, and
 * how the page lies. A letter of another file than the one on screen, or one that cannot be found
 * any more, has no place.
 */
data class LettersNow(val letters: List<LetterOnScreen?>, val lying: PageLying)

/** A box on an EPUB's screen, in pixels from the top left of its pages. */
data class ScreenBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Words of an EPUB's text as they stand on screen: what they say, their place in the book, the boxes around them. */
data class WordsOnScreen(val location: EpubLocation, val text: String, val boxes: List<ScreenBox>)
