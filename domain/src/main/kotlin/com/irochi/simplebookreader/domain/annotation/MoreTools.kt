package com.irochi.simplebookreader.domain.annotation

/** The side of the page area the tool box is kept at. */
enum class BoxSide {
    TOP, BOTTOM, LEFT, RIGHT;

    /** Along the left or right side the tools stand one under another. */
    val upright: Boolean get() = this == LEFT || this == RIGHT

    companion object {
        /**
         * The side nearest to where the tool box was let go: [x] and [y] are that spot, measured
         * from the top left corner of an area [width] wide and [height] tall.
         */
        fun nearest(x: Float, y: Float, width: Float, height: Float): BoxSide {
            val toEdges = mapOf(LEFT to x, RIGHT to width - x, TOP to y, BOTTOM to height - y)
            return toEdges.minBy { it.value }.key
        }
    }
}

/** What the eraser takes: everything it touches, or only highlighting, or only tapes. */
enum class Erasable {
    ALL, HIGHLIGHTER, TAPE;

    fun takes(annotation: PageAnnotation): Boolean = this == ALL || this == kindOf(annotation)

    /** The narrower kind an annotation is; [ALL] for one that is neither highlighting nor a tape. */
    private fun kindOf(annotation: PageAnnotation): Erasable {
        val family = (annotation as? PageAnnotation.Ink)?.stroke?.kind?.family
        return when {
            family == LineFamily.TAPE -> TAPE
            family == LineFamily.MARKER || annotation is PageAnnotation.Highlight -> HIGHLIGHTER
            else -> ALL
        }
    }
}

/** A pen the reader keeps to take up again: its kind, and how it was set. */
data class FavoritePen(val kind: PenKind, val nib: Nib)

/**
 * How the reader set the tools beyond the pens themselves, and where the tool box is. Like the
 * pens, it is kept for every book.
 */
data class MoreTools(
    /** The tools whose lines, drawn nearly straight, are made straight. */
    val straight: Set<LineFamily> = emptySet(),
    /** The tools whose lines are made as thick as the text they are drawn over is tall. */
    val fitText: Set<LineFamily> = emptySet(),
    /** A line drawn as a circle, an oval, a triangle or a rectangle is made into a neat one. */
    val shapes: Boolean = false,
    val erases: Erasable = Erasable.ALL,
    /** The selection tool drags out a rectangle; otherwise it draws a free loop. */
    val boxSelect: Boolean = false,
    /** A line only partly inside the loop is selected too. */
    val partly: Boolean = true,
    /** What is printed on the tape; null for a tape of one plain colour. */
    val tapePattern: TapePattern? = TapePattern.CROSSES,
    /** The colour and size the style tool gives the lines it touches. */
    val style: Nib = Nib(InkColor(FIRST_STYLE), FIRST_STYLE_SIZE),
    /** The colours offered on the tool box itself. */
    val quick: List<InkColor> = FIRST_QUICK.map(::InkColor),
    /** The pen size offered on the tool box itself. */
    val quickSize: Int = FIRST_QUICK_SIZE,
    /** The colours the reader chose last from the colour picker, the newest first. */
    val recent: List<InkColor> = emptyList(),
    val favorites: List<FavoritePen> = emptyList(),
    val side: BoxSide = BoxSide.TOP,
) {
    /** The colours chosen last, after [color] was chosen: it comes first, and only so many are kept. */
    fun chose(color: InkColor): MoreTools = copy(recent = (listOf(color) + recent).distinct().take(MOST_RECENT))

    /** The quick colours with the one at [index] changed to [color]. */
    fun withQuick(index: Int, color: InkColor): MoreTools =
        copy(quick = quick.mapIndexed { at, kept -> if (at == index) color else kept })

    /** The favourites with [pen] added, if it is not one already; the oldest goes when there are too many. */
    fun keeping(pen: FavoritePen): MoreTools = copy(favorites = (favorites - pen + pen).takeLast(MOST_FAVORITES))

    fun dropping(pen: FavoritePen): MoreTools = copy(favorites = favorites - pen)

    companion object {
        const val MOST_RECENT = 7
        const val MOST_FAVORITES = 9
        private const val FIRST_STYLE = 0xFFD32F2F.toInt()
        private const val FIRST_STYLE_SIZE = 30
        private const val FIRST_QUICK_SIZE = 12
        private val FIRST_QUICK = listOf(0xFFF08070.toInt(), 0xFF98D8CC.toInt(), 0xFF143848.toInt())
    }
}

/** [family] added to the set when [on], and taken out of it otherwise. */
fun Set<LineFamily>.with(family: LineFamily, on: Boolean): Set<LineFamily> = if (on) this + family else this - family
