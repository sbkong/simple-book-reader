package com.irochi.simplebookreader.domain.annotation

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.floatOrNull

/**
 * The highlights in an annotation set, or null when the text is not one. Annotations that cannot
 * be shown (no quoted text, or no file named) are left out.
 */
fun decodeAnnotationSet(json: String): List<SharedHighlight>? =
    itemsOf(json)?.mapNotNull(::highlightOf)

private fun highlightOf(item: JsonObject): SharedHighlight? {
    val target = item.part("target")
    val body = item.part("body")
    val passage = passageOf(target)
    val id = item.filled("id")?.removePrefix(URN)
    if (passage == null || id == null || saysItIsABookmark(item)) return null
    return SharedHighlight(
        id = id,
        passage = passage,
        color = HighlightColor.ofStandardName(body.text("color")),
        note = body.filled("value"),
        chapter = headingOf(target),
        createdAt = millisOf(item.text("created")),
    )
}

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

internal fun progressionIn(selectors: List<JsonObject>): Float? {
    val value = selectors.firstOrNull { it.text("type") == PROGRESSION }?.get("value")
    return (value as? JsonPrimitive)?.floatOrNull
}

internal fun headingOf(target: JsonObject): String? {
    val headings = (target["meta"] as? JsonObject)?.get("headings") as? JsonArray
    return headings.orEmpty().filterIsInstance<JsonObject>().firstNotNullOfOrNull { it.text("txt") }
}
