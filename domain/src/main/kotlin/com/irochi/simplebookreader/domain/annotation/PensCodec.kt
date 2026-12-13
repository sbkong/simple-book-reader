package com.irochi.simplebookreader.domain.annotation

/**
 * The pens and tools as one line of text, to keep: "name=value" parts joined by semicolons.
 * Reading takes each part on its own, so a part that is missing or no longer understood gives
 * that one setting as the reader first finds it and leaves the rest as they were kept.
 */
fun Pens.encoded(): String = (
    listOf(
        PEN to penType.name,
        MARKER to markerType.name,
        ONLY to penOnly,
        STARTS to penStarts,
        TURNS to penTurns,
        BACK to penGoesBack,
        CUTS to eraserCuts,
        STRAIGHT to more.straight.joinToString(AMONG) { it.name },
        FIT to more.fitText.joinToString(AMONG) { it.name },
        SHAPES to more.shapes,
        ERASES to more.erases.name,
        BOX to more.boxSelect,
        PARTLY to more.partly,
        PATTERN to (more.tapePattern?.name ?: NONE),
        STYLE to written(more.style),
        QUICK to more.quick.joinToString(AMONG) { it.argb.toString() },
        QUICK_SIZE to more.quickSize,
        RECENT to more.recent.joinToString(AMONG) { it.argb.toString() },
        FAVORITES to more.favorites.joinToString(AMONG) { it.kind.name + OF + written(it.nib) },
        SIDE to more.side.name,
    ) + nibs.map { (kind, nib) -> NIB + kind.name to written(nib) } +
        lines.map { (kind, line) -> LINE + kind.name to line.name }
    ).joinToString(PART) { (name, value) -> "$name$IS$value" }

/** Reads what [encoded] wrote. Text that is not that gives everything as the reader first finds it. */
fun decodedPens(text: String?): Pens {
    val kept = Kept(text)
    val first = Pens()
    val nibs = PenKind.entries.mapNotNull { kind -> nibOrNull(kept[NIB + kind.name])?.let { kind to it } }.toMap()
    return Pens(
        penType = kept.named(PEN, PenKind.of(LineFamily.PEN), first.penType),
        markerType = kept.named(MARKER, PenKind.of(LineFamily.MARKER), first.markerType),
        nibs = nibs,
        lines = linesKept(kept),
        penOnly = kept.flag(ONLY, first.penOnly),
        penStarts = kept.flag(STARTS, first.penStarts),
        penTurns = kept.flag(TURNS, first.penTurns),
        penGoesBack = kept.flag(BACK, first.penGoesBack),
        eraserCuts = kept.flag(CUTS, first.eraserCuts),
        more = moreTools(kept),
    )
}

/** The kind of line kept for each pen that has kinds of line. */
private fun linesKept(kept: Kept): Map<PenKind, PenLine> = PenKind.entries.filter { it.lined }
    .mapNotNull { kind -> PenLine.entries.firstOrNull { it.name == kept[LINE + kind.name] }?.let { kind to it } }
    .toMap()

private fun moreTools(kept: Kept): MoreTools {
    val first = MoreTools()
    return quicks(kept, first).copy(
        straight = kept.among(STRAIGHT, LineFamily.entries),
        fitText = kept.among(FIT, LineFamily.entries),
        shapes = kept.flag(SHAPES, first.shapes),
        erases = kept.named(ERASES, Erasable.entries, first.erases),
        boxSelect = kept.flag(BOX, first.boxSelect),
        partly = kept.flag(PARTLY, first.partly),
        tapePattern = pattern(kept[PATTERN], first.tapePattern),
        style = nibOrNull(kept[STYLE]) ?: first.style,
        side = kept.named(SIDE, BoxSide.entries, first.side),
    )
}

/** What the reader keeps at hand: the quick colours and size, the colours picked last, and the favourite pens. */
private fun quicks(kept: Kept, first: MoreTools): MoreTools {
    val quick = kept.colors(QUICK).takeIf { it.size == first.quick.size }
    return first.copy(
        quick = quick ?: first.quick,
        quickSize = kept.size(QUICK_SIZE, first.quickSize),
        recent = kept.colors(RECENT).take(MoreTools.MOST_RECENT),
        favorites = kept.list(FAVORITES).mapNotNull(::favoriteOrNull).take(MoreTools.MOST_FAVORITES),
    )
}

/** The parts of a kept line of text, by name. */
private class Kept(text: String?) {
    private val parts: Map<String, String> = text.orEmpty().split(PART)
        .map { it.split(IS, limit = 2) }
        .filter { it.size == 2 }
        .associate { it[0] to it[1] }

    operator fun get(name: String): String? = parts[name]

    fun flag(name: String, otherwise: Boolean): Boolean = parts[name]?.toBooleanStrictOrNull() ?: otherwise

    /** A size from 1 to 100; anything else is [otherwise]. */
    fun size(name: String, otherwise: Int): Int = parts[name]?.toIntOrNull()?.takeIf { it in Nib.SIZES } ?: otherwise

    fun <E : Enum<E>> named(name: String, among: List<E>, otherwise: E): E =
        among.firstOrNull { it.name == parts[name] } ?: otherwise

    fun <E : Enum<E>> among(name: String, all: List<E>): Set<E> = all.filter { it.name in list(name) }.toSet()

    fun list(name: String): List<String> = parts[name]?.split(AMONG).orEmpty().filter { it.isNotEmpty() }

    fun colors(name: String): List<InkColor> = list(name).mapNotNull { it.toIntOrNull() }.map(::InkColor)
}

private fun written(nib: Nib): String = listOf(nib.color.argb, nib.size, nib.strength).joinToString(WITHIN)

/** A nib read back; null unless it is a colour, a size and a strength that a nib can have. */
internal fun nibOrNull(text: String?): Nib? {
    val numbers = text?.split(WITHIN)?.mapNotNull { it.toIntOrNull() }.orEmpty()
    val whole = numbers.size == NIB_PARTS && numbers[1] in Nib.SIZES && numbers[2] in Nib.SIZES
    return if (whole) Nib(InkColor(numbers[0]), numbers[1], numbers[2]) else null
}

private fun favoriteOrNull(text: String): FavoritePen? {
    val kind = PenKind.entries.firstOrNull { it.family != LineFamily.TAPE && it.name == text.substringBefore(OF) }
    val nib = nibOrNull(text.substringAfter(OF, ""))
    return if (kind == null || nib == null) null else FavoritePen(kind, nib)
}

/** The tape's pattern as kept: a pattern's name, a dash for a plain tape, and anything else as at first. */
private fun pattern(name: String?, otherwise: TapePattern?): TapePattern? =
    if (name == NONE) null else TapePattern.entries.firstOrNull { it.name == name } ?: otherwise

private const val PART = ";"
private const val IS = "="
private const val AMONG = "+"
private const val WITHIN = "/"
private const val OF = ":"
private const val NONE = "-"
private const val NIB_PARTS = 3
private const val PEN = "pen"
private const val MARKER = "marker"
private const val NIB = "nib."
private const val LINE = "line."
private const val ONLY = "only"
private const val STARTS = "starts"
private const val TURNS = "turns"
private const val BACK = "back"
private const val CUTS = "cuts"
private const val STRAIGHT = "straight"
private const val FIT = "fit"
private const val SHAPES = "shapes"
private const val ERASES = "erases"
private const val BOX = "box"
private const val PARTLY = "partly"
private const val PATTERN = "pattern"
private const val STYLE = "style"
private const val QUICK = "quick"
private const val QUICK_SIZE = "qsize"
private const val RECENT = "recent"
private const val FAVORITES = "fav"
private const val SIDE = "side"
