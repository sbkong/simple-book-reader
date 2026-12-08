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
 * space where the search has one and as nothing where it has none. With [Spacing.IGNORED] no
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
 * A text as it is compared: each of its [letters] is whole, a run of spaces is one space and a
 * run that holds a line break is one [LINE_END]; with spacing ignored there are neither. For
 * every letter, [starts] and [ends] say which stretch of the text it was made from.
 */
private class Folded(val letters: String, private val starts: List<Int>, private val ends: List<Int>) {
    /** Where [length] letters from [at] lie in the text. */
    fun inText(at: Int, length: Int): TextRange {
        val start = starts[at]
        return TextRange(start, ends[at + length - 1] - start)
    }

    /** How many letters from [at] make up [words], or none when the words are not there. */
    fun lettersTakenBy(words: String, at: Int): Int {
        var here = at
        var wanted = 0
        // A match does not start on a line end.
        var fits = letters[at] != LINE_END
        while (fits && wanted < words.length && here < letters.length) {
            val step = step(letters[here], words[wanted])
            fits = step != null
            here++
            wanted += step ?: 0
        }
        return if (fits && wanted == words.length) here - at else 0
    }
}

/**
 * Whether the letter [inText] can stand where the search has [wanted]: 1 when it is that letter,
 * 0 when it is a line end inside a word, which is passed over, and null when it does not fit.
 */
private fun step(inText: Char, wanted: Char): Int? = when {
    inText == LINE_END -> if (wanted == SPACE) 1 else 0
    inText.equals(wanted, ignoreCase = true) -> 1
    else -> null
}

private fun fold(text: String, spacing: Spacing): Folded {
    val letters = StringBuilder()
    val starts = mutableListOf<Int>()
    val ends = mutableListOf<Int>()
    var at = 0
    while (at < text.length) {
        val gap = text[at].isWhitespace()
        val end = if (gap) endOfGap(text, at) else endOfLetter(text, at)
        val made = if (gap) gapAs(text.substring(at, end), spacing) else wholeLetter(text.substring(at, end))
        letters.append(made)
        repeat(made.length) {
            starts += at
            ends += end
        }
        at = end
    }
    return Folded(letters.toString(), starts, ends)
}

private fun wholeLetter(parts: String): String = Normalizer.normalize(parts, Normalizer.Form.NFC)

/** What a run of spaces counts as: nothing when spacing is ignored, else a line end or one space. */
private fun gapAs(gap: String, spacing: Spacing): String = when {
    spacing == Spacing.IGNORED -> ""
    gap.any { it == '\n' || it == '\r' } -> LINE_END.toString()
    else -> SPACE.toString()
}

private fun endOfGap(text: String, start: Int): Int {
    var end = start + 1
    while (end < text.length && text[end].isWhitespace()) end++
    return end
}

private const val SPACE = ' '
private const val LINE_END = '\n'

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
