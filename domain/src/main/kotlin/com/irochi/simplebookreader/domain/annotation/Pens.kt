package com.irochi.simplebookreader.domain.annotation

import kotlinx.coroutines.flow.Flow

/** How thick a line the pen or highlighter draws. */
enum class PenWidth { THIN, MEDIUM, THICK }

/** The colours the pen writes in. They cover what is under them. */
enum class PenColor(val argb: Int) {
    BLACK(0xFF1A1A1A.toInt()),
    RED(0xFFD32F2F.toInt()),
    BLUE(0xFF1976D2.toInt()),
    GREEN(0xFF388E3C.toInt()),
    ORANGE(0xFFF57C00.toInt()),
    PURPLE(0xFF7B1FA2.toInt()),
}

/** The colours the highlighter marks in. Each is see-through, so text under it stays readable. */
enum class MarkerColor(val argb: Int) {
    YELLOW(SEE_THROUGH_YELLOW),
    GREEN(SEE_THROUGH_GREEN),
    BLUE(SEE_THROUGH_BLUE),
    PINK(SEE_THROUGH_PINK),
    ORANGE(SEE_THROUGH_ORANGE),
    PURPLE(SEE_THROUGH_PURPLE),
}

// Each is about a third as strong as the full colour.
private const val SEE_THROUGH_YELLOW = 0x59FFEB3B
private const val SEE_THROUGH_GREEN = 0x5976FF03
private const val SEE_THROUGH_BLUE = 0x5940C4FF
private const val SEE_THROUGH_PINK = 0x59FF4081
private const val SEE_THROUGH_ORANGE = 0x59FF9100
private const val SEE_THROUGH_PURPLE = 0x59E040FB

/**
 * The pen and the highlighter as the reader set them. The choice is kept for every book. Widths
 * are fractions of the page's width, so a line looks the same at any zoom.
 */
data class Pens(
    val penColor: PenColor = PenColor.BLACK,
    val penWidth: PenWidth = PenWidth.MEDIUM,
    val markerColor: MarkerColor = MarkerColor.YELLOW,
    val markerWidth: PenWidth = PenWidth.MEDIUM,
    /** Only a pen draws lines; a finger or a resting hand never does. */
    val penOnly: Boolean = false,
    /** The eraser takes out only the part of a line it passes over, instead of the whole line. */
    val eraserCuts: Boolean = false,
    /** The other tools, and where the tool box is. */
    val more: MoreTools = MoreTools(),
) {
    /** The colour of the highlighter, which is also what marked text is tinted with. */
    val markerInk: InkColor get() = InkColor(markerColor.argb)

    /** How thick the pen's line is under a medium press. */
    val penWidthOfPage: Float get() = PEN_WIDTHS.getValue(penWidth)

    val markerWidthOfPage: Float get() = MARKER_WIDTHS.getValue(markerWidth)

    /** A line drawn with the pen; [pressures] says how hard it pressed at each point, if it could tell. */
    fun pen(points: List<PagePoint>, pressures: List<Float> = emptyList()): Stroke =
        Stroke(points, InkColor(penColor.argb), penWidthOfPage, PenKind.PEN, pressures)

    /** A line drawn with the highlighter. It is one thickness however hard it is pressed. */
    fun highlighter(points: List<PagePoint>): Stroke = Stroke(points, markerInk, markerWidthOfPage, PenKind.HIGHLIGHTER)

    /** A band laid with the tape. It covers what is under it. */
    fun tape(points: List<PagePoint>): Stroke =
        Stroke(points, InkColor(more.tapeColor.argb), widthOf(PenKind.TAPE, more.tapeWidth), PenKind.TAPE)

    /** [stroke] as the style tool leaves it: in its colour and thickness, and still the kind of line it was. */
    fun restyled(stroke: Stroke): Stroke =
        stroke.recoloured(InkColor(more.styleColor.argb)).copy(widthOfPage = widthOf(stroke.kind, more.styleWidth))

    /** The pens with the pen in [color], which also becomes the first of the quick colours. */
    fun withPenColor(color: PenColor): Pens = copy(penColor = color, more = more.used(color))

    /**
     * The line as it is kept: made into a neat shape or a straight line when the reader asked for
     * that and it was drawn as one, and otherwise as it was drawn. [pageAspect] is the page's
     * width divided by its height.
     */
    fun neat(points: List<PagePoint>, pageAspect: Float): List<PagePoint> {
        val shape = if (more.shapes) neatShape(points, pageAspect) else null
        val line = if (more.straight) straightLine(points, pageAspect) else null
        return shape ?: line ?: points
    }

    /** The choice as one short line of text. */
    fun encoded(): String =
        listOf(penColor.name, penWidth.name, markerColor.name, markerWidth.name, penOnly, eraserCuts, more.encoded())
            .joinToString(",")

    companion object {
        /** Reads what [encoded] wrote. Anything else, a part that is no longer known included, gives the defaults. */
        fun decoded(text: String?): Pens {
            val parts = text?.split(",").orEmpty()
            val penColor = PenColor.entries.firstOrNull { it.name == parts.getOrNull(0) }
            val penWidth = PenWidth.entries.firstOrNull { it.name == parts.getOrNull(1) }
            val markerColor = MarkerColor.entries.firstOrNull { it.name == parts.getOrNull(2) }
            val markerWidth = PenWidth.entries.firstOrNull { it.name == parts.getOrNull(MARKER_WIDTH_PART) }
            val whole = listOf(penColor, penWidth, markerColor, markerWidth).none { it == null }
            // What was written before the pen-only choice existed has no fifth part: any touch draws.
            // The same goes for the eraser, written sixth: without it the eraser takes whole lines.
            val penOnly = parts.getOrNull(PEN_ONLY_PART).toBoolean()
            val cuts = parts.getOrNull(ERASER_PART).toBoolean()
            // And for everything written after those: each part missing is as the reader first finds it.
            val more = MoreTools.decoded(parts.drop(MORE_FROM))
            if (!whole) return Pens()
            return Pens(penColor!!, penWidth!!, markerColor!!, markerWidth!!, penOnly, cuts, more)
        }

        /** How thick a line of [kind] is at the thickness chosen, as a fraction of the page's width. */
        fun widthOf(kind: PenKind, width: PenWidth): Float = when (kind) {
            PenKind.PEN -> PEN_WIDTHS
            PenKind.HIGHLIGHTER -> MARKER_WIDTHS
            PenKind.TAPE -> TAPE_WIDTHS
        }.getValue(width)

        private const val MORE_FROM = 6
        private val TAPE_WIDTHS = mapOf(PenWidth.THIN to 0.02f, PenWidth.MEDIUM to 0.035f, PenWidth.THICK to 0.055f)

        private const val MARKER_WIDTH_PART = 3
        private const val PEN_ONLY_PART = 4
        private const val ERASER_PART = 5
        private val PEN_WIDTHS = mapOf(PenWidth.THIN to 0.002f, PenWidth.MEDIUM to 0.004f, PenWidth.THICK to 0.008f)
        private val MARKER_WIDTHS = mapOf(PenWidth.THIN to 0.02f, PenWidth.MEDIUM to 0.03f, PenWidth.THICK to 0.045f)
    }
}

/** Remembers how the reader set the pen and the highlighter. */
interface PenSettings {
    /** The current setting, and every later change. */
    fun pens(): Flow<Pens>

    suspend fun save(pens: Pens)
}
