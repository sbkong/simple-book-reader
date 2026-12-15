package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex

/** Each point as "x,y", or "x,y,pressure" when the stroke knows how hard the pen pressed. */
internal fun spots(stroke: Stroke): String = stroke.points.indices.joinToString(" ") { index ->
    val point = stroke.points[index]
    (listOf(point.x, point.y) + listOfNotNull(stroke.pressures.getOrNull(index))).joinToString(",")
}

internal fun decodeInk(page: PageIndex, fields: List<String>): PageAnnotation? =
    fields.takeIf { it.size == INK_FIELDS }
        ?.let(::penOrNull)
        ?.let { pen -> strokeOrNull(fields[INK_FIELDS - 1].split(" ").map(::spotOrNull), pen) }
        ?.let { PageAnnotation.Ink(page, it) }

/** A point of a stroke as it was read: where it is, and how hard the pen pressed if that was written. */
private class Spot(val point: PagePoint, val pressure: Float?)

private fun spotOrNull(text: String): Spot? {
    val numbers = text.split(",")
    val point = pointOrNull(numbers.take(2).joinToString(","))
    return when {
        point == null -> null
        numbers.size == 2 -> Spot(point, null)
        else -> pressureOrNull(numbers.drop(2))?.let { Spot(point, it) }
    }
}

/** The one number after a point's place, when it is a pressure from 0 to 1. */
private fun pressureOrNull(rest: List<String>): Float? = rest.singleOrNull()?.toFloatOrNull()?.takeIf { it in 0f..1f }

/**
 * The kind of pen as it is written down: its name, and after a colon the pattern of a patterned
 * tape or the dashes or dots of a broken line.
 */
internal fun kindWritten(stroke: Stroke): String =
    listOfNotNull(stroke.kind.name, stroke.pattern?.name ?: stroke.dash?.name).joinToString(PATTERN) +
        stroke.whole?.let { WHOLE + it }.orEmpty()

/** The colour, thickness and kind of pen a stroke was drawn with, and its pattern or its dashes if it has them. */
private class Pen(
    val color: InkColor,
    val width: Float,
    val kind: PenKind,
    val marked: String,
    val whole: String? = null,
) {
    val pattern: TapePattern? get() = TapePattern.entries.firstOrNull { it.name == marked }
    val dash: PenLine? get() = PenLine.entries.firstOrNull { it.broken && it.name == marked }
}

private fun penOrNull(fields: List<String>): Pen? {
    val color = fields[0].toIntOrNull()
    val width = fields[1].toFloatOrNull()?.takeIf { it > 0f }
    // After the kind and what marks it, the name of the stroke the line is a stretch of, if it is one.
    val described = fields[2].substringBefore(WHOLE)
    val whole = fields[2].substringAfter(WHOLE, "").ifEmpty { null }
    val kind = PenKind.entries.firstOrNull { it.name == described.substringBefore(PATTERN) }
    val marked = described.substringAfter(PATTERN, "")
    if (color == null || width == null || kind == null) return null
    return Pen(InkColor(color), width, kind, marked, whole)
}

/**
 * A stroke through the points, or null when there are none, one of them could not be read, or
 * pressure was written for some points and not for others.
 */
private fun strokeOrNull(spots: List<Spot?>, pen: Pen): Stroke? {
    val read = spots.filterNotNull()
    val pressures = read.mapNotNull { it.pressure }
    val whole = read.isNotEmpty() && read.size == spots.size && (pressures.isEmpty() || pressures.size == read.size)
    val line = {
        Stroke(read.map { it.point }, pen.color, pen.width, pen.kind, pressures, pen.pattern, pen.dash, pen.whole)
    }
    return if (whole) line() else null
}

private const val INK_FIELDS = 4
private const val PATTERN = ":"
private const val WHOLE = "#"
