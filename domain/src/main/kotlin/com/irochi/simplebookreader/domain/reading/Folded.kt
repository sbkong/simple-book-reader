package com.irochi.simplebookreader.domain.reading

import java.text.Normalizer

/**
 * A text as it is compared: each of its [letters] is whole, a run of spaces is one space and a
 * run that holds a line break is one [LINE_END]; with spacing ignored there are neither. For
 * every letter, [starts] and [ends] say which stretch of the text it was made from.
 */
internal class Folded(val letters: String, private val starts: List<Int>, private val ends: List<Int>) {
    /** Where [length] letters from [at] lie in the text. */
    fun inText(at: Int, length: Int): TextRange {
        val start = starts[at]
        return TextRange(start, ends[at + length - 1] - start)
    }

    /** How many letters from [at] make up [words], or none when the words are not there. */
    fun lettersTakenBy(words: String, at: Int): Int {
        var here = at
        var wanted = 0
        // A match does not start on a line end or where a word was broken.
        var fits = letters[at] != LINE_END && letters[at] != WORD_BREAK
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
 * 0 when it is a line end or a word break inside a word, which is passed over, and null when it
 * does not fit.
 */
private fun step(inText: Char, wanted: Char): Int? = when {
    inText == LINE_END -> if (wanted == SPACE) 1 else 0
    inText == WORD_BREAK -> if (wanted == HYPHEN) 1 else 0
    inText.equals(wanted, ignoreCase = true) -> 1
    else -> null
}

internal fun fold(text: String, spacing: Spacing): Folded {
    val letters = StringBuilder()
    val starts = mutableListOf<Int>()
    val ends = mutableListOf<Int>()
    var at = 0
    while (at < text.length) {
        val piece = pieceAt(text, at, spacing)
        letters.append(piece.made)
        repeat(piece.made.length) {
            starts += at
            ends += piece.end
        }
        at = piece.end
    }
    return Folded(letters.toString(), starts, ends)
}

/** The next stretch of a text: what it counts as when compared, and where it ends. */
private class Piece(val made: String, val end: Int)

private fun pieceAt(text: String, at: Int, spacing: Spacing): Piece {
    val broken = endOfWordBreak(text, at)
    return when {
        broken > at -> Piece(WORD_BREAK.toString(), broken)
        text[at].isWhitespace() -> endOfGap(text, at).let { Piece(gapAs(text.substring(at, it), spacing), it) }
        else -> {
            val end = endOfLetter(text, at)
            Piece(Normalizer.normalize(text.substring(at, end), Normalizer.Form.NFC), end)
        }
    }
}

/**
 * Where the word break starting at [at] ends, or [at] itself when there is none there. A word is
 * broken by a hyphen with the line ending right after it, which is taken together with that line
 * end, and by the marks some books put where a word may or did break.
 */
private fun endOfWordBreak(text: String, at: Int): Int = when {
    text[at] in BREAK_MARKS -> endOfLineAfter(text, at) ?: (at + 1)
    text[at] in HYPHENS && joinsAWord(text, at) -> endOfLineAfter(text, at) ?: at
    else -> at
}

/** A dash standing on its own at the end of a line joins nothing; one right after a letter does. */
private fun joinsAWord(text: String, at: Int): Boolean = at > 0 && text[at - 1].isLetterOrDigit()

/** Where the spaces after [at] end, when a line ends among them; null when the line goes on. */
private fun endOfLineAfter(text: String, at: Int): Int? {
    val gapEnd = if (at + 1 < text.length && text[at + 1].isWhitespace()) endOfGap(text, at + 1) else at + 1
    return gapEnd.takeIf { text.substring(at + 1, gapEnd).any { it == '\n' || it == '\r' } }
}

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

internal const val SPACE = ' '
internal const val LINE_END = '\n'
private const val HYPHEN = '-'

/** Stands for a place where a word was broken; it is the soft hyphen, which means just that. */
private const val WORD_BREAK = '\u00AD'

/** What ends a line inside a word: the hyphen, the typographic hyphen and the break marks. */
private const val HYPHENS = "-\u2010"

/** Marks that say a word may break or did break here, wherever they stand: they are never part of the word. */
private const val BREAK_MARKS = "\u00AD\u0002\uFFFE"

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
