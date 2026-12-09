package com.irochi.simplebookreader.domain.reading

import kotlin.math.max
import kotlin.math.min

/** A search through a book stops after this many matches; more would not be read anyway. */
const val MOST_MATCHES = 500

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

/** How much the spaces in the search words count. */
enum class Spacing {
    /** A space must be where one was typed, and nowhere else. */
    AS_TYPED,

    /** Spaces are not looked at: the words are found however they are spaced. */
    IGNORED,
}

/**
 * Every place [query] appears in [text], whatever the letter case. Matches do not overlap.
 *
 * Text taken out of a book does not read the way it was typed: a line ends wherever the page is
 * full, in the middle of a word as readily as between two, and Korean syllables may come as
 * separate letters. So letters are joined into whole characters, and a line break counts as a
 * space where the search has one and as nothing where it has none. A hyphen that ends a line is
 * where a word was broken, so the word is found with or without it. With [Spacing.IGNORED] no
 * space counts at all. A match is reported as it lies in [text], line break included.
 */
fun findMatches(text: String, query: String, spacing: Spacing = Spacing.AS_TYPED): List<TextRange> {
    val words = fold(query, spacing).letters.replace(LINE_END, SPACE).trim()
    if (words.isEmpty()) return emptyList()
    val folded = fold(text, spacing)
    val found = mutableListOf<TextRange>()
    var at = 0
    while (at < folded.letters.length) {
        val taken = folded.lettersTakenBy(words, at)
        if (taken > 0) found += folded.inText(at, taken)
        at += maxOf(taken, 1)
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
