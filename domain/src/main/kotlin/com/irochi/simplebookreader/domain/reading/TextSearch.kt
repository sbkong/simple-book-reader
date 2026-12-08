package com.irochi.simplebookreader.domain.reading

import java.text.Normalizer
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

/**
 * Every place [query] appears in [text]. Matches do not overlap.
 *
 * Text taken out of a book rarely reads the way it was typed: a word is cut where the line ends,
 * spaces are missing or doubled, and Korean syllables may come as separate letters. So both sides
 * are compared without their spaces and line breaks, with letters joined into whole characters,
 * and whatever the letter case. A match is reported as it lies in [text], line break and all.
 */
fun findMatches(text: String, query: String): List<TextRange> {
    val words = fold(query).letters
    if (words.isEmpty()) return emptyList()
    val folded = fold(text)
    val starts = generateSequence(folded.letters.indexOf(words, ignoreCase = true)) { last ->
        folded.letters.indexOf(words, last + words.length, ignoreCase = true)
    }
    return starts.takeWhile { it >= 0 }.map { folded.inText(it, words.length) }.toList()
}

/**
 * A text as it is compared: [letters] holds no spaces and each letter is whole. For every letter,
 * [starts] and [ends] say which stretch of the text it was made from.
 */
private class Folded(val letters: String, private val starts: List<Int>, private val ends: List<Int>) {
    /** Where [length] letters from [at] lie in the text. */
    fun inText(at: Int, length: Int): TextRange {
        val start = starts[at]
        return TextRange(start, ends[at + length - 1] - start)
    }
}

private fun fold(text: String): Folded {
    val letters = StringBuilder()
    val starts = mutableListOf<Int>()
    val ends = mutableListOf<Int>()
    var at = 0
    while (at < text.length) {
        val end = endOfLetter(text, at)
        if (!text[at].isWhitespace()) {
            val whole = Normalizer.normalize(text.substring(at, end), Normalizer.Form.NFC)
            letters.append(whole)
            repeat(whole.length) {
                starts += at
                ends += end
            }
        }
        at = end
    }
    return Folded(letters.toString(), starts, ends)
}

/** Where the letter starting at [start] ends: it takes the parts written after it that belong to it. */
private fun endOfLetter(text: String, start: Int): Int {
    var end = start + 1
    while (end < text.length && text[end].belongsToTheLetterBefore()) end++
    return end
}

/** The vowel and final consonant of a Korean syllable written in parts, an accent, or the second half of a pair. */
private fun Char.belongsToTheLetterBefore(): Boolean =
    this in JOINING_JAMO || category in MARKS || isLowSurrogate()

private val JOINING_JAMO = '\u1160'..'\u11FF'
private val MARKS = setOf(
    CharCategory.NON_SPACING_MARK,
    CharCategory.COMBINING_SPACING_MARK,
    CharCategory.ENCLOSING_MARK,
)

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
