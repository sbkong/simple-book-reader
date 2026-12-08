package com.irochi.simplebookreader.domain.annotation

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant
import java.time.format.DateTimeParseException

/** The annotations in an annotation set, or null when the text is not one. */
internal fun itemsOf(json: String): List<JsonObject>? {
    val set = try {
        Json.parseToJsonElement(json) as? JsonObject
    } catch (expectedForOtherFiles: SerializationException) {
        null
    }
    val items = set?.takeIf { it.text("type") == SET_TYPE }?.get("items") as? JsonArray
    return items?.filterIsInstance<JsonObject>()
}

internal fun JsonObject.part(key: String): JsonObject = get(key) as? JsonObject ?: NOTHING

/** Text that says something; an empty value is the same as none. */
internal fun JsonObject.filled(key: String): String? = text(key)?.takeIf { it.isNotBlank() }

/** Stands in for a part an annotation left out, so the rest can be read the same way. */
private val NOTHING = JsonObject(emptyMap())

internal fun JsonObject.text(key: String): String? = (get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content

internal fun JsonArray?.orEmpty(): List<JsonElement> = this ?: emptyList()

/** A date another reader wrote badly is not worth losing the highlight over. */
internal fun millisOf(isoTime: String?): Long = try {
    if (isoTime == null) 0 else Instant.parse(isoTime).toEpochMilli()
} catch (expectedFromOtherReaders: DateTimeParseException) {
    0
}
