package com.irochi.simplebookreader.domain.annotation

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * A bookmark as it is written to, and read from, an annotation file: the file inside the book
 * ([source]) and how far through that file it is. It quotes no text and carries no note.
 */
data class SharedBookmark(
    val id: String,
    val source: String,
    val progression: Float?,
    val chapter: String?,
    val createdAt: Long,
)

/**
 * The bookmarks in an annotation set, or null when the text is not one. A bookmark is an
 * annotation that says it is one (Thorium Reader's bookmarks do, and quote the text at their place
 * as well), or one that says nothing, quotes no text and has nothing written on it.
 */
fun decodeBookmarks(json: String): List<SharedBookmark>? = itemsOf(json)?.mapNotNull(::bookmarkOf)

internal fun bookmarkItem(bookmark: SharedBookmark): JsonObject = buildJsonObject {
    put("@context", ANNOTATION_CONTEXT)
    put("id", URN + bookmark.id)
    put("type", "Annotation")
    put("created", isoTime(bookmark.createdAt))
    put("motivation", BOOKMARKING)
    putJsonObject("target") {
        put("source", bookmark.source)
        if (bookmark.chapter != null) {
            putJsonObject("meta") {
                putJsonArray("headings") {
                    add(buildJsonObject { put("level", 1); put("txt", bookmark.chapter) })
                }
            }
        }
        putJsonArray("selector") {
            if (bookmark.progression != null) {
                add(buildJsonObject { put("type", PROGRESSION); put("value", bookmark.progression) })
            }
        }
    }
}

private fun bookmarkOf(item: JsonObject): SharedBookmark? {
    val target = item.part("target")
    val source = target.filled("source")
    val id = item.filled("id")?.removePrefix(URN)
    if (source == null || id == null || !isBookmark(item, target)) return null
    val selectors = (target["selector"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    return SharedBookmark(id, source, progressionIn(selectors), headingOf(target), millisOf(item.text("created")))
}

private fun isBookmark(item: JsonObject, target: JsonObject): Boolean {
    val selectors = (target["selector"] as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    val quotesText = selectors.any { it.text("type") == QUOTE }
    return saysItIsABookmark(item) || (!quotesText && item["body"] == null)
}

/** True when the annotation calls itself a bookmark; it is then never read as a highlight. */
internal fun saysItIsABookmark(item: JsonObject): Boolean = item.text("motivation") == BOOKMARKING

private const val BOOKMARKING = "bookmarking"
