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
        val line = (annotation as? PageAnnotation.Ink)?.stroke?.kind
        return when {
            line == PenKind.TAPE -> TAPE
            line == PenKind.HIGHLIGHTER || annotation is PageAnnotation.Highlight -> HIGHLIGHTER
            else -> ALL
        }
    }
}

/**
 * How the reader set the tools beyond the pen and the highlighter, and where the tool box is. Like
 * the pens, it is kept for every book.
 */
data class MoreTools(
    /** A line drawn nearly straight with the pen, the highlighter or the tape is made straight. */
    val straight: Boolean = false,
    /** A line drawn as a circle, an oval, a triangle or a rectangle is made into a neat one. */
    val shapes: Boolean = false,
    val erases: Erasable = Erasable.ALL,
    /** The selection tool drags out a rectangle; otherwise it draws a free loop. */
    val boxSelect: Boolean = false,
    /** A line only partly inside the loop is selected too. */
    val partly: Boolean = true,
    val tapeColor: PenColor = PenColor.ORANGE,
    val tapeWidth: PenWidth = PenWidth.MEDIUM,
    /** The colour and thickness the style tool gives the lines it touches. */
    val styleColor: PenColor = PenColor.RED,
    val styleWidth: PenWidth = PenWidth.MEDIUM,
    /** The pen colours offered on the tool box itself, the one used last first. */
    val quick: List<PenColor> = listOf(PenColor.BLACK, PenColor.RED, PenColor.BLUE),
    val side: BoxSide = BoxSide.TOP,
) {
    /** The quick colours after [color] was used: it comes first, and there stay as many as before. */
    fun used(color: PenColor): MoreTools = copy(quick = (listOf(color) + quick).distinct().take(quick.size))

    fun encoded(): String = listOf(
        straight, shapes, erases.name, boxSelect, partly, tapeColor.name, tapeWidth.name,
        styleColor.name, styleWidth.name, quick.joinToString(AMONG) { it.name }, side.name,
    ).joinToString(",")

    companion object {
        /** Reads the parts [encoded] wrote. A part that is missing or no longer known gives its default. */
        fun decoded(parts: List<String>): MoreTools {
            val usual = MoreTools()
            return MoreTools(
                straight = flag(parts, 0, usual.straight),
                shapes = flag(parts, 1, usual.shapes),
                erases = named(parts, 2, Erasable.entries, usual.erases),
                boxSelect = flag(parts, BOX_PART, usual.boxSelect),
                partly = flag(parts, PARTLY_PART, usual.partly),
                tapeColor = named(parts, TAPE_COLOR_PART, PenColor.entries, usual.tapeColor),
                tapeWidth = named(parts, TAPE_WIDTH_PART, PenWidth.entries, usual.tapeWidth),
                styleColor = named(parts, STYLE_COLOR_PART, PenColor.entries, usual.styleColor),
                styleWidth = named(parts, STYLE_WIDTH_PART, PenWidth.entries, usual.styleWidth),
                quick = quickAmong(parts, usual.quick),
                side = named(parts, SIDE_PART, BoxSide.entries, usual.side),
            )
        }

        private fun flag(parts: List<String>, at: Int, otherwise: Boolean): Boolean =
            parts.getOrNull(at)?.toBooleanStrictOrNull() ?: otherwise

        private fun <E : Enum<E>> named(parts: List<String>, at: Int, among: List<E>, otherwise: E): E =
            among.firstOrNull { it.name == parts.getOrNull(at) } ?: otherwise

        /** The quick colours are kept only when all of them are still known. */
        private fun quickAmong(parts: List<String>, otherwise: List<PenColor>): List<PenColor> {
            val names = parts.getOrNull(QUICK_PART)?.split(AMONG).orEmpty()
            val known = names.mapNotNull { name -> PenColor.entries.firstOrNull { it.name == name } }
            return known.takeIf { it.size == otherwise.size } ?: otherwise
        }

        private const val AMONG = "/"
        private const val BOX_PART = 3
        private const val PARTLY_PART = 4
        private const val TAPE_COLOR_PART = 5
        private const val TAPE_WIDTH_PART = 6
        private const val STYLE_COLOR_PART = 7
        private const val STYLE_WIDTH_PART = 8
        private const val QUICK_PART = 9
        private const val SIDE_PART = 10
    }
}
