package com.irochi.simplebookreader.domain.annotation

import kotlinx.coroutines.flow.Flow

/**
 * How one drawing tool is set: its colour, its size from 1 to 100, and for a highlighter how
 * strongly it marks, in percent. Every pen, both highlighters and the tape have one of their own.
 */
data class Nib(val color: InkColor, val size: Int, val strength: Int = FULL) {
    init {
        require(size in SIZES) { "A size runs from 1 to 100: $size" }
        require(strength in SIZES) { "A strength runs from 1 to 100: $strength" }
    }

    /** The colour as it marks the page: see-through by as much as the strength is short of full. */
    val ink: InkColor get() = InkColor(((strength * OPAQUE / FULL) shl ALPHA_SHIFT) or (color.argb and RGB))

    companion object {
        val SIZES = 1..100
        const val FULL = 100
        private const val OPAQUE = 255
        private const val ALPHA_SHIFT = 24
        private const val RGB = 0x00FFFFFF
    }
}

/**
 * The drawing tools as the reader set them: which pen and which highlighter are in use, and how
 * each kind of pen, highlighter and tape is set. The choice is kept for every book. Sizes become
 * fractions of the page's width, so a line looks the same at any zoom.
 */
data class Pens(
    val penType: PenKind = PenKind.PEN,
    val markerType: PenKind = PenKind.HIGHLIGHTER,
    /** The kinds the reader has set; any other kind is as the reader first finds it. */
    val nibs: Map<PenKind, Nib> = emptyMap(),
    /** The kind of line the reader chose for the ballpoint and the pencil; either is as at first until then. */
    val lines: Map<PenKind, PenLine> = emptyMap(),
    /** Only a pen draws lines; a finger or a resting hand never does. */
    val penOnly: Boolean = false,
    /** A pen touching a page that is being read begins annotating, and draws its line. */
    val penStarts: Boolean = true,
    /** A pen turns the pages of a book being read, as a finger does. Without, it is kept for writing. */
    val penTurns: Boolean = true,
    /** A pen swiping in from the side of the screen goes back, as the device has a finger do. Without, it does not. */
    val penGoesBack: Boolean = true,
    /** The eraser takes out only the part of a line it passes over, instead of the whole line. */
    val eraserCuts: Boolean = false,
    /** The other tools, and where the tool box is. */
    val more: MoreTools = MoreTools(),
    /**
     * How much of the width lines are measured by one page of the book takes: all of it in a book
     * with pages. Where a line lies on something wider than a page, as on an EPUB's screen seen as
     * the middle of a page three screens wide, lines are as much thinner by that measure, and a
     * tool reaches as much less far, so that both are what they are on a page. It is not kept.
     */
    val pageShare: Float = 1f,
) {
    fun nibOf(kind: PenKind): Nib = nibs[kind] ?: FIRST_NIBS.getValue(kind)

    /** The pens with [kind] set to [nib]. */
    fun with(kind: PenKind, nib: Nib): Pens = copy(nibs = nibs + (kind to nib))

    /** The kind of line [kind] draws; null for a pen that draws only one kind. */
    fun lineOf(kind: PenKind): PenLine? = if (kind.lined) lines[kind] ?: FIRST_LINES.getValue(kind) else null

    /** The pens with [kind] drawing [line]. */
    fun with(kind: PenKind, line: PenLine): Pens {
        require(kind.lined) { "Only the ballpoint and the pencil have kinds of line: $kind" }
        return copy(lines = lines + (kind to line))
    }

    /** The colour of the highlighter in use, which is also what marked text is tinted with. */
    val markerInk: InkColor get() = nibOf(markerType).ink

    /** A line drawn with the pen in use; [pressures] says how hard it pressed at each point, if it could tell. */
    fun pen(points: List<PagePoint>, pressures: List<Float> = emptyList()): Stroke {
        val line = lineOf(penType)
        val heeded = if (penType in PRESSED || line == PenLine.VARIABLE) pressures else emptyList()
        val nib = nibOf(penType)
        return Stroke(points, nib.ink, wide(penType, nib.size), penType, heeded, dash = line?.takeIf { it.broken })
    }

    /** A line drawn with the highlighter in use. It is one thickness however hard it is pressed. */
    fun highlighter(points: List<PagePoint>): Stroke =
        Stroke(points, markerInk, wide(markerType, nibOf(markerType).size), markerType)

    /** A band laid with the tape, in its colour or with its pattern. It covers what is under it. */
    fun tape(points: List<PagePoint>): Stroke {
        val nib = nibOf(PenKind.TAPE)
        val ground = more.tapePattern?.let { InkColor(it.ground) } ?: nib.ink
        return Stroke(points, ground, wide(PenKind.TAPE, nib.size), PenKind.TAPE, pattern = more.tapePattern)
    }

    /** [stroke] as the style tool leaves it: in its colour and size, and still the kind of line it was. */
    fun restyled(stroke: Stroke): Stroke =
        stroke.recoloured(more.style.color).copy(widthOfPage = wide(stroke.kind, more.style.size), pattern = null)

    /** How thick a line of [kind] is at [size] where these pens draw: by the width lines are measured by there. */
    private fun wide(kind: PenKind, size: Int): Float = widthOf(kind, size) * pageShare

    /**
     * The line as it is kept: made into a neat shape or a straight line when the reader asked for
     * that and it was drawn as one, and otherwise as it was drawn. Straight lines are asked for
     * separately for pens, highlighters and the tape ([family]). [pageAspect] is the page's width
     * divided by its height.
     */
    fun neat(family: LineFamily, points: List<PagePoint>, pageAspect: Float): List<PagePoint> {
        val shape = if (more.shapes) neatShape(points, pageAspect) else null
        val line = if (family in more.straight) straightLine(points, pageAspect) else null
        return shape ?: line ?: points
    }

    companion object {
        /** How thick a line of [kind] is at [size], as a fraction of a page's width. */
        fun widthOf(kind: PenKind, size: Int): Float = size * WIDTH_OF_ONE.getValue(kind.family)

        private val WIDTH_OF_ONE =
            mapOf(LineFamily.PEN to 0.00025f, LineFamily.MARKER to 0.0006f, LineFamily.TAPE to 0.0011f)

        /** The pens whose line answers to how hard the pen is pressed. */
        private val PRESSED = setOf(PenKind.PEN, PenKind.BRUSH)

        /** The ballpoint is one thickness, as it always was, and the pencil a little uneven. */
        private val FIRST_LINES = mapOf(PenKind.BALLPOINT to PenLine.FIXED, PenKind.PENCIL to PenLine.VARIABLE)

        /** A pencil does not at first mark as solidly as ink. */
        private const val PENCIL_STRENGTH = 75
        private const val MARKING = 35

        /** Every kind as the reader first finds it. */
        private val FIRST_NIBS = mapOf(
            PenKind.PEN to Nib(InkColor(0xFF1A1A1A.toInt()), 16),
            PenKind.CALLIGRAPHY to Nib(InkColor(0xFF252525.toInt()), 30),
            PenKind.BALLPOINT to Nib(InkColor(0xFF1447FF.toInt()), 16),
            PenKind.PENCIL to Nib(InkColor(0xFF646464.toInt()), 12, PENCIL_STRENGTH),
            PenKind.BRUSH to Nib(InkColor(0xFF252525.toInt()), 40),
            PenKind.HIGHLIGHTER to Nib(InkColor(0xFFFFEB3B.toInt()), 50, MARKING),
            PenKind.MARKER to Nib(InkColor(0xFF76FF03.toInt()), 50, MARKING),
            PenKind.TAPE to Nib(InkColor(0xFFF8C9A8.toInt()), 50),
        )
    }
}

/** How far a tool that reaches [ofAPage] of a page's width reaches where these pens draw. */
fun Pens.reach(ofAPage: Float): Float = ofAPage * pageShare

/** Remembers how the reader set the pen and the highlighter. */
interface PenSettings {
    /** The current setting, and every later change. */
    fun pens(): Flow<Pens>

    suspend fun save(pens: Pens)
}
