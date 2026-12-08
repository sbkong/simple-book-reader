package com.irochi.simplebookreader.domain.annotation

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull
import java.time.Instant
import java.time.format.DateTimeParseException

/**
 * The highlights in an annotation set, or null when the text is not one. Annotations that cannot
 * be shown (no quoted text, or no file named) are left out.
 */
fun decodeAnnotationSet(json: String): List<SharedHighlight>? {
    val set = try {
        Json.parseToJsonElement(json) as? JsonObject
    } catch (expectedForOtherFiles: SerializationException) {
        null
    }
    val items = set?.takeIf { it.text("type") == SET_TYPE }?.get("items") as? JsonArray
    return items?.mapNotNull { (it as? JsonObject)?.let(::highlightOf) }
}

private fun highlightOf(item: JsonObject): SharedHighlight? {
    val target = item.part("target")
    val body = item.part("body")
    val passage = passageOf(target)
    val id = item.filled("id")?.removePrefix(URN)
    if (passage == null || id == null) return null
    return SharedHighlight(
        id = id,
        passage = passage,
        color = HighlightColor.ofStandardName(body.text("color")),
        note = body.filled("value"),
        chapter = headingOf(target),
        createdAt = millisOf(item.text("created")),
    )
}

private fun JsonObject.part(key: String): JsonObject = get(key) as? JsonObject ?: NOTHING

/** Text that says something; an empty value is the same as none. */
private fun JsonObject.filled(key: String): String? = text(key)?.takeIf { it.isNotBlank() }

/** Stands in for a part an annotation left out, so the rest can be read the same way. */
private val NOTHING = JsonObject(emptyMap())

/** The quoted words a target points at, or null when it names no file or quotes nothing. */
private fun passageOf(target: JsonObject): SharedPassage? {
    val selectors = (target["selector"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    val quote = selectors.firstOrNull { it.text("type") == QUOTE }
    val source = target.text("source")
    val exact = quote?.text("exact")
    if (source == null || exact.isNullOrBlank()) return null
    val around = quote.text("prefix").orEmpty() to quote.text("suffix").orEmpty()
    return SharedPassage(source, exact, around.first, around.second, progressionIn(selectors))
}

private fun progressionIn(selectors: List<JsonObject>): Float? {
    val value = selectors.firstOrNull { it.text("type") == PROGRESSION }?.get("value")
    return (value as? JsonPrimitive)?.floatOrNull
}

private fun headingOf(target: JsonObject): String? {
    val headings = (target["meta"] as? JsonObject)?.get("headings") as? JsonArray
    return headings.orEmpty().filterIsInstance<JsonObject>().firstNotNullOfOrNull { it.text("txt") }
}

private fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

private fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

/** A date another reader wrote badly is not worth losing the highlight over. */
private fun millisOf(isoTime: String?): Long = try {
    if (isoTime == null) 0 else Instant.parse(isoTime).toEpochMilli()
} catch (expectedFromOtherReaders: DateTimeParseException) {
    0
}
