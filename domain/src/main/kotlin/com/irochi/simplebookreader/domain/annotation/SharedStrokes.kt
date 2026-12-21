package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Strokes drawn by hand have no place among the annotations readers exchange: the standard knows
 * marked words, not lines. An annotation set carries them beside its annotations, under a name of
 * this app's own, which other readers pass over; this app reads them back as they were.
 */
internal fun strokesItem(strokes: List<TiedStroke>): JsonArray = JsonArray(strokes.map(::strokeItem))

private fun strokeItem(stroke: TiedStroke): JsonObject = buildJsonObject {
    put("id", stroke.id)
    put("created", stroke.createdAt)
    put("locator", stroke.location.locator)
    put("progress", stroke.location.progress)
    put("left", stroke.frame.left)
    put("top", stroke.frame.top)
    put("side", stroke.frame.side)
    put("stroke", stroke.strokeKept())
    stroke.setAs?.let { set ->
        put("setSize", set.fontSizePercent)
        put("setFont", set.font.name)
        put("setSpacing", set.lineSpacing.name)
    }
}

/**
 * The strokes drawn by hand that an annotation set carries: none when it carries none, or the
 * text is no annotation set. A stroke that cannot be read is left out.
 */
fun decodeStrokes(json: String): List<TiedStroke> {
    val set = try {
        Json.parseToJsonElement(json) as? JsonObject
    } catch (expectedForOtherFiles: SerializationException) {
        null
    }
    val carried = set?.takeIf { it.text("type") == SET_TYPE }?.get(STROKES) as? JsonArray
    return carried.orEmpty().filterIsInstance<JsonObject>().mapNotNull(::strokeOf)
}

private fun strokeOf(item: JsonObject): TiedStroke? {
    val id = item.filled("id")
    val at = placeOf(item)
    val frame = frameOf(item)
    val stroke = item.text("stroke")?.let(::strokeRead)
    val created = item.number("created")?.longOrNull ?: 0
    val read = listOf(id, at, frame, stroke).none { it == null }
    return if (read) TiedStroke(id!!, at!!, frame!!, stroke!!, setAsOf(item), created) else null
}

private fun placeOf(item: JsonObject): EpubLocation? {
    val locator = item.filled("locator")
    val progress = item.number("progress")?.floatOrNull
    return if (locator == null || progress == null) null else EpubLocation(locator, progress)
}

private fun frameOf(item: JsonObject): InkFrame? {
    val sides = listOf("left", "top", "side").mapNotNull { item.number(it)?.floatOrNull }
    val (left, top, side) = sides.takeIf { it.size == FRAME && it.last() > 0f } ?: return null
    return InkFrame(left, top, side)
}

/** How the text was set when the stroke was drawn; nothing when any part of it is missing or cannot be read. */
private fun setAsOf(item: JsonObject): EpubTypography? {
    val font = EpubFont.entries.firstOrNull { it.name == item.text("setFont") }
    val spacing = LineSpacing.entries.firstOrNull { it.name == item.text("setSpacing") }
    val sizes = EpubTypography.MIN_PERCENT..EpubTypography.MAX_PERCENT
    val size = item.number("setSize")?.intOrNull?.takeIf { it in sizes }
    return if (size == null || font == null || spacing == null) null else EpubTypography(size, font, spacing)
}

/**
 * The file of the book the stroke's letter stands in, as the place it is tied to names it; null
 * where the place names none.
 */
val TiedStroke.file: String?
    get() = try {
        (Json.parseToJsonElement(location.locator) as? JsonObject)?.filled("href")
    } catch (expectedOfAPlaceThatIsNoObject: SerializationException) {
        null
    }

private fun JsonObject.number(key: String): JsonPrimitive? = (get(key) as? JsonPrimitive)?.takeIf { !it.isString }

/** The name the strokes go under in an annotation set: this app's own, as the standard has none for them. */
private const val FRAME = 3

internal const val STROKES = "simple-book-reader:strokes"
