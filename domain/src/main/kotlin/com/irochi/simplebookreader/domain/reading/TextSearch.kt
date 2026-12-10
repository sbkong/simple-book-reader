package com.irochi.simplebookreader.domain.reading

import kotlin.math.max
import kotlin.math.min

/**
 * The match the reader is looking at among all that a search found; [at] counts from 0. From it
 * the reader steps to the match before and the one after, in the order of the book.
 */
data class FoundAmong<T>(val hits: List<SearchHit<T>>, val at: Int) {
    init {
        require(at in hits.indices) { "There is no match number $at among ${hits.size}" }
    }

    val hit: SearchHit<T> get() = hits[at]

    /** Which match this is, counted the way a reader counts: the first is 1. */
    val number: Int get() = at + 1

    /** The match after this one, or null at the last. */
    val next: FoundAmong<T>? get() = if (at < hits.lastIndex) copy(at = at + 1) else null

    /** The match before this one, or null at the first. */
    val previous: FoundAmong<T>? get() = if (at > 0) copy(at = at - 1) else null
}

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

/**
 * Every place [query] appears in [text], whatever the letter case. Matches do not overlap.
 *
 * Text taken out of a book does not read the way it was typed: a line ends wherever the page is
 * full, in the middle of a word as readily as between two, and Korean syllables may come as
 * separate letters. So letters are joined into whole characters, and a line break counts as a
 * space where the search has one and as nothing where it has none. A hyphen that ends a line is
 * where a word was broken, so the word is found with or without it. Any other space must be
 * where one was typed, and nowhere else. A match is reported as it lies in [text], line break included.
 */
fun findMatches(text: String, query: String): List<TextRange> {
    val words = fold(query).letters.replace(LINE_END, SPACE).trim()
    if (words.isEmpty()) return emptyList()
    val folded = fold(text)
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
