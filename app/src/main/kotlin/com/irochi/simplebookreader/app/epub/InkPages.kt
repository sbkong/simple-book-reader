package com.irochi.simplebookreader.app.epub

import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.WordsOnScreen
import com.irochi.simplebookreader.domain.reading.EpubLocation

/**
 * The pages as drawing on them needs them: they say which letter is nearest a spot, where kept
 * letters stand now, and what words lie between two spots. Spots are in pixels from the pages'
 * top left.
 */
interface InkPages {
    /** Null where the pages have no text. */
    suspend fun letterAt(x: Float, y: Float): LetterOnScreen?

    /**
     * Where the letters at [places] stand on the pages just now, and how the page lies: what a
     * layer over the pages draws kept strokes by. Null where the pages cannot tell.
     */
    suspend fun lettersNow(places: List<EpubLocation>): LettersNow? = null

    /** The words between two spots, whichever comes first in the text; null when none lie between them. */
    suspend fun wordsBetween(from: Pair<Float, Float>, to: Pair<Float, Float>): WordsOnScreen? = null
}

/** Pages nothing can be drawn on. */
object NoInkPages : InkPages {
    override suspend fun letterAt(x: Float, y: Float): LetterOnScreen? = null
}
