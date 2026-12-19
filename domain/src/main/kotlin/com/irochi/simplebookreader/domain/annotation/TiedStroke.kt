package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography

/**
 * A square on an EPUB's page, measured from the top left corner of a letter's box in sizes of the
 * page's text: where it begins, and how long its [side] is. When the text is set larger the
 * square is larger, and it goes wherever its letter goes.
 */
data class InkFrame(val left: Float, val top: Float, val side: Float) {
    init {
        require(side > 0f) { "A frame has a size: $side" }
    }
}

/**
 * A stroke the reader drew on an EPUB's page: the very stroke a book with pages keeps, with its
 * kind of pen, its pressures and whatever else, but tied to a letter of the text instead of lying
 * on a page. Its points are measured within [frame], and its thickness is a share of the frame's
 * side. [setAs] is how the text was set when it was drawn, where that is known.
 */
data class TiedStroke(
    val id: String,
    val location: EpubLocation,
    val frame: InkFrame,
    val stroke: Stroke,
    val setAs: EpubTypography?,
    val createdAt: Long,
) {
    /** The stroke as one line of text for keeping, in the form the strokes of a book with pages are kept in. */
    fun strokeKept(): String = encodeAnnotation(PageAnnotation.Ink(InkScreen.PAGE, stroke))
}

/** Reads what [TiedStroke.strokeKept] wrote; null for anything else. */
fun strokeRead(text: String): Stroke? = (decodeAnnotation(InkScreen.PAGE, text) as? PageAnnotation.Ink)?.stroke

/**
 * The stroke as it lies on [screen] just now, its letter standing where [letter] says and the
 * text as large as it says. Null when not all of it lies on the screen's page: such a stroke is
 * left out rather than shown cut, so that nothing is lost of it when what is shown is kept again.
 */
fun TiedStroke.shownOn(screen: InkScreen, letter: LetterOnScreen): PageAnnotation.Ink? {
    val side = frame.side * letter.textSize
    val left = letter.left + frame.left * letter.textSize
    val top = letter.top + frame.top * letter.textSize
    val points = stroke.points.map { screen.onPage(left + it.x * side, top + it.y * side) }
    if (points.any { it == null }) return null
    val wide = screen.widthOfPage(stroke.widthOfPage * side)
    val there = stroke.copy(points = points.filterNotNull(), widthOfPage = wide, whole = null)
    return PageAnnotation.Ink(InkScreen.PAGE, there)
}

/**
 * A line on [screen]'s page as a stroke tied to [letter]: kept in the smallest square that holds
 * it, which for a dot is as large as the dot is thick. The screen is one page, so the line is a
 * stroke of its own, whatever longer stroke it may have been a stretch of.
 */
fun PageAnnotation.Ink.tiedTo(
    letter: LetterOnScreen,
    screen: InkScreen,
    stamp: InkStamp,
    setAs: EpubTypography? = null,
): TiedStroke {
    require(letter.textSize > 0f) { "A letter is of some size: ${letter.textSize}" }
    val pixels = stroke.points.map(screen::pixelOf)
    val wide = screen.pixelsWide(stroke.widthOfPage)
    val square = Square.around(pixels, atLeast = wide)
    val size = letter.textSize
    val frame = InkFrame((square.left - letter.left) / size, (square.top - letter.top) / size, square.side / size)
    val kept = stroke.copy(points = pixels.map(square::within), widthOfPage = wide / square.side, whole = null)
    return TiedStroke(stamp.id, letter.location, frame, kept, setAs, stamp.at)
}

/** A square to measure within: where it begins and how long its side is, in whatever the spots are given in. */
private class Square(val left: Float, val top: Float, val side: Float) {
    /** A spot as shares of the square's side. Rounding may put one a hair outside: it is kept on the edge. */
    fun within(spot: Pair<Float, Float>): PagePoint {
        val across = ((spot.first - left) / side).coerceIn(0f, 1f)
        return PagePoint(across, ((spot.second - top) / side).coerceIn(0f, 1f))
    }

    companion object {
        /** The smallest square that holds all of [spots], from their top left, and no smaller than [atLeast]. */
        fun around(spots: List<Pair<Float, Float>>, atLeast: Float): Square {
            val across = spots.map { it.first }
            val down = spots.map { it.second }
            val side = maxOf(across.max() - across.min(), down.max() - down.min(), atLeast)
            return Square(across.min(), down.min(), side)
        }
    }
}

/** The pixel in the middle of what the line covers on [screen]: the letter nearest it is what the line is tied to. */
fun PageAnnotation.Ink.middleOn(screen: InkScreen): Pair<Float, Float> {
    val pixels = stroke.points.map(screen::pixelOf)
    val across = pixels.map { it.first }
    val down = pixels.map { it.second }
    return Pair((across.min() + across.max()) / 2f, (down.min() + down.max()) / 2f)
}

/**
 * A line drawn before strokes were kept whole, as the stroke nearest to how it looked: a line of
 * one thickness, a ballpoint's, or a marker's where what was under it showed through.
 */
fun EpubInk.asTiedStroke(): TiedStroke {
    val measured = spots.map { it.x to it.y }
    val square = Square.around(measured, atLeast = width)
    val kind = if (seeThrough) PenKind.MARKER else PenKind.BALLPOINT
    val stroke = Stroke(measured.map(square::within), color, width / square.side, kind)
    return TiedStroke(id, location, InkFrame(square.left, square.top, square.side), stroke, setAs = null, createdAt)
}

/** A stroke on screen, and the kept stroke it was shown from. */
data class ShownStroke(val kept: TiedStroke, val shown: PageAnnotation.Ink)

/**
 * The [strokes] as they lie on [screen] with their letters standing where [now] says, each letter
 * in the place its stroke has among the strokes. A stroke whose letter has no place just now, or
 * that does not all lie on the screen's page, is not among them.
 */
fun strokesShownOn(screen: InkScreen, strokes: List<TiedStroke>, now: LettersNow): List<ShownStroke> =
    strokes.zip(now.letters).mapNotNull { (stroke, letter) ->
        letter?.let { stroke.shownOn(screen, it) }?.let { ShownStroke(stroke, it) }
    }

/**
 * What differs between the strokes put on the screen and what the reader has made of them: the
 * kept strokes that are [gone], by their ids, and the lines that are [fresh], new or changed,
 * which are to be tied to letters and kept.
 */
data class InkChanges(val gone: Set<String>, val fresh: List<PageAnnotation.Ink>) {
    val none: Boolean get() = gone.isEmpty() && fresh.isEmpty()
}

/**
 * Sets what was [shown] against what is on the screen's page [now]. A line still there as it was
 * shown is left alone; a moved or restyled line is no longer the line that was shown, so the
 * kept stroke goes and the line is fresh. Of lines exactly alike, each stands for one.
 */
fun changesSince(shown: List<ShownStroke>, now: List<PageAnnotation>): InkChanges {
    val unmatched = now.filterIsInstance<PageAnnotation.Ink>().toMutableList()
    val gone = shown.filterNot { unmatched.remove(it.shown) }.map { it.kept.id }
    return InkChanges(gone.toSet(), unmatched)
}
