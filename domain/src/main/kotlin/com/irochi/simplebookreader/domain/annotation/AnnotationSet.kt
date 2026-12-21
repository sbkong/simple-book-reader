package com.irochi.simplebookreader.domain.annotation

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.time.Instant

/**
 * The words a highlight marks, in the form other EPUB readers exchange: the file inside the book
 * ([source]), the words themselves with a little of what is around them, and how far through that
 * file they are.
 */
data class SharedPassage(
    val source: String,
    val exact: String,
    val prefix: String,
    val suffix: String,
    val progression: Float?,
)

/** A highlight as it is written to, and read from, an annotation file. */
data class SharedHighlight(
    val id: String,
    val passage: SharedPassage,
    val color: HighlightColor,
    val note: String?,
    val chapter: String?,
    val createdAt: Long,
)

/** What an annotation file says about the book it belongs to. */
data class SharedBook(val title: String, val identifier: String?)

/** The identity of one written file: a fresh id and when it was made. */
data class SetStamp(val id: String, val generatedAt: Long)

/**
 * The highlights and bookmarks as a Readium annotation set, the `.annotation` file Thorium Reader
 * and others open. Each highlight quotes its text, which is what those readers need to find it
 * again; a bookmark only says how far into its file it is. Strokes drawn by hand are carried along
 * for this app to read back.
 */
fun encodeAnnotationSet(
    book: SharedBook,
    highlights: List<SharedHighlight>,
    stamp: SetStamp,
    bookmarks: List<SharedBookmark> = emptyList(),
    strokes: List<TiedStroke> = emptyList(),
): String =
    buildJsonObject {
        put("@context", ANNOTATION_CONTEXT)
        put("id", URN + stamp.id)
        put("type", SET_TYPE)
        putJsonObject("generator") {
            put("id", GENERATOR_ID)
            put("type", "Software")
            put("name", GENERATOR_NAME)
        }
        put("generated", isoTime(stamp.generatedAt))
        put("title", book.title)
        putJsonObject("about") {
            if (book.identifier != null) putJsonArray("dc:identifier") { add(JsonPrimitive(book.identifier)) }
            put("dc:format", "application/epub+zip")
            put("dc:title", book.title)
        }
        put("items", JsonArray(highlights.map(::annotationOf) + bookmarks.map(::bookmarkItem)))
        // What the reader drew by hand is no annotation of the standard's: it goes beside them, under our own name.
        if (strokes.isNotEmpty()) put(STROKES, strokesItem(strokes))
    }.toString()

private fun annotationOf(highlight: SharedHighlight): JsonObject = buildJsonObject {
    put("@context", ANNOTATION_CONTEXT)
    put("id", URN + highlight.id)
    put("type", "Annotation")
    put("created", isoTime(highlight.createdAt))
    // The body is written even with no note, because it is where the colour goes.
    putJsonObject("body") {
        put("type", "TextualBody")
        put("value", highlight.note.orEmpty())
        put("format", "text/plain")
        put("color", highlight.color.standardName)
        put("highlight", "solid")
    }
    putJsonObject("target") {
        put("source", highlight.passage.source)
        if (highlight.chapter != null) {
            putJsonObject("meta") {
                putJsonArray("headings") {
                    add(buildJsonObject { put("level", 1); put("txt", highlight.chapter) })
                }
            }
        }
        put("selector", selectorsOf(highlight.passage))
    }
}

private fun selectorsOf(passage: SharedPassage): JsonArray = buildJsonArray {
    add(
        buildJsonObject {
            put("type", QUOTE)
            put("exact", passage.exact)
            put("prefix", passage.prefix)
            put("suffix", passage.suffix)
        },
    )
    if (passage.progression != null) {
        add(buildJsonObject { put("type", PROGRESSION); put("value", passage.progression) })
    }
}

internal fun isoTime(millis: Long): String = Instant.ofEpochMilli(millis).toString()

internal const val ANNOTATION_CONTEXT = "http://www.w3.org/ns/anno.jsonld"
internal const val SET_TYPE = "AnnotationSet"
internal const val QUOTE = "TextQuoteSelector"
internal const val PROGRESSION = "ProgressionSelector"
internal const val URN = "urn:uuid:"
private const val GENERATOR_ID = "https://github.com/sbkong/simple-book-reader"
private const val GENERATOR_NAME = "Simple Book Reader"
