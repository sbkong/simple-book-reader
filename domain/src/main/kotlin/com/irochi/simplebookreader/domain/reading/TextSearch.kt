package com.irochi.simplebookreader.domain.reading

import kotlin.math.max
import kotlin.math.min

/** A run of characters in a text: where it starts and how long it is. */
data class TextRange(val start: Int, val length: Int) {
    init {
        require(start >= 0) { "A range cannot start before the text: $start" }
        require(length >= 1) { "A range holds at least one character: $length" }
    }

    /** The position just after the last character. */
    val end: Int get() = start + length
}

/** A short piece of text around a match, for showing in a list. [match] is where the match sits in [text]. */
data class Snippet(val text: String, val match: TextRange)

/** One place the searched words were found. [target] says where, in whatever form the book's engine uses. */
data class SearchHit<out T>(val target: T, val range: TextRange, val snippet: Snippet)

/** Every place [query] appears in [text], ignoring letter case and spaces around the query. Matches do not overlap. */
fun findMatches(text: String, query: String): List<TextRange> {
    val words = query.trim()
    if (words.isEmpty()) return emptyList()
    val found = mutableListOf<TextRange>()
    var from = text.indexOf(words, ignoreCase = true)
    while (from >= 0) {
        found += TextRange(from, words.length)
        from = text.indexOf(words, from + words.length, ignoreCase = true)
    }
    return found
}

/**
 * The match with up to [context] characters on each side, line breaks and runs of spaces turned
 * into single spaces, and an ellipsis on a side where text was left out.
 */
fun snippetAround(text: String, match: TextRange, context: Int): Snippet {
    val from = max(0, match.start - context)
    val to = min(text.length, match.end + context)
    val lead = if (from > 0) ELLIPSIS else ""
    val trail = if (to < text.length) ELLIPSIS else ""
    val before = text.substring(from, match.start).singleSpaced().trimStart()
    val found = text.substring(match.start, match.end).singleSpaced()
    val after = text.substring(match.end, to).singleSpaced().trimEnd()
    return Snippet(lead + before + found + after + trail, TextRange(lead.length + before.length, found.length))
}

private fun String.singleSpaced(): String = replace(WHITESPACE, " ")

private val WHITESPACE = Regex("[ \t\r\n]+")
private const val ELLIPSIS = "…"
