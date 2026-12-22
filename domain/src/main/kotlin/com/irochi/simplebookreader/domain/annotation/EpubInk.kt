package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.reading.EpubLocation
import java.util.Locale

/**
 * A spot of a line drawn on an EPUB page: how far across and down it lies from the top left of the
 * letter the line is tied to, in sizes of the page's text.
 */
data class InkSpot(val x: Float, val y: Float)

/**
 * A line the reader drew by hand on an EPUB page. An EPUB has no fixed pages: its text is set anew
 * for every screen and every size of text. So the line is tied to one letter, at [location], and
 * measured from it in sizes of the text. However the text is set, the line is drawn beside that
 * letter and as large as the text makes it; the words around it may by then break otherwise.
 */
data class EpubInk(
    val id: String,
    val location: EpubLocation,
    val spots: List<InkSpot>,
    val color: InkColor,
    /** How thick the line is, in sizes of the text. */
    val width: Float,
    /** A highlighter's line: what is under it shows through, and letters stay as dark as they were. */
    val seeThrough: Boolean,
    val createdAt: Long,
) {
    init {
        require(spots.isNotEmpty()) { "A line has at least one spot" }
        require(width > 0f) { "A line has a thickness: $width" }
    }

    /** The spots as text for keeping: "x,y" for each, with spaces between. */
    fun spotsEncoded(): String = spots.joinToString(BETWEEN_SPOTS) { "${it.x.kept()}$IN_SPOT${it.y.kept()}" }

    companion object {
        /** Reads what [spotsEncoded] wrote. A spot that cannot be read is left out. */
        fun spotsDecoded(text: String): List<InkSpot> = text.split(BETWEEN_SPOTS).mapNotNull { spot ->
            val (x, y) = spot.split(IN_SPOT).map(String::toFloatOrNull).plus(listOf(null, null))
            if (x != null && y != null) InkSpot(x, y) else null
        }

        private const val BETWEEN_SPOTS = " "
        private const val IN_SPOT = ","

        /** A hundredth of the text's size is finer than a pen can be told to draw. */
        private fun Float.kept(): String = String.format(Locale.ROOT, "%.2f", this)
    }
}

/**
 * A letter of an EPUB's text as it stands on screen just now: where it is in the book, the top
 * left corner of its box in screen pixels, and how many screen pixels one size of the text is.
 */
data class LetterOnScreen(val location: EpubLocation, val left: Float, val top: Float, val textSize: Float)

/** The id and time a new line is given. */
data class InkStamp(val id: String, val at: Long)
