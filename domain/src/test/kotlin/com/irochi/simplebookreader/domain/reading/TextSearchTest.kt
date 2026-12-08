package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class TextSearchTest {
    @Test
    fun `every place the words appear is found whatever the letter case`() {
        assertEquals(
            listOf(TextRange(4, 5), TextRange(16, 5)),
            findMatches("The Quick brown QUICK fox", "quick"),
        )
    }

    @Test
    fun `korean text is found`() {
        assertEquals(listOf(TextRange(6, 5)), findMatches("이번 장은 강화 학습을 다룹니다", "강화 학습"))
    }

    @Test
    fun `matches do not overlap`() {
        assertEquals(listOf(TextRange(0, 2), TextRange(2, 2)), findMatches("aaaaa", "aa"))
    }

    @Test
    fun `nothing is found for words that are not there or for an empty search`() {
        assertEquals(emptyList<TextRange>(), findMatches("The quick brown fox", "wolf"))
        assertEquals(emptyList<TextRange>(), findMatches("The quick brown fox", ""))
        assertEquals(emptyList<TextRange>(), findMatches("The quick brown fox", "   "))
        assertEquals(emptyList<TextRange>(), findMatches("", "fox"))
    }

    @Test
    fun `spaces around the search words are ignored`() {
        assertEquals(listOf(TextRange(16, 3)), findMatches("The quick brown fox", "  fox "))
    }

    @Test
    fun `a range has a start and at least one character`() {
        assertThrows(IllegalArgumentException::class.java) { TextRange(-1, 3) }
        assertThrows(IllegalArgumentException::class.java) { TextRange(0, 0) }
        assertEquals(9, TextRange(4, 5).end)
    }

    @Test
    fun `a snippet shows the match with a little text on both sides`() {
        val text = "one two three four five six seven eight nine ten"

        val snippet = snippetAround(text, TextRange(14, 4), context = 10)

        assertEquals("…two three four five six…", snippet.text)
        assertEquals("four", snippet.text.substring(snippet.match.start, snippet.match.end))
    }

    @Test
    fun `a snippet at the edge of the text has no ellipsis on that side`() {
        val text = "alpha beta gamma"

        assertEquals("alpha beta…", snippetAround(text, TextRange(0, 5), context = 5).text)
        assertEquals("…beta gamma", snippetAround(text, TextRange(11, 5), context = 5).text)
        assertEquals("alpha beta gamma", snippetAround(text, TextRange(6, 4), context = 50).text)
    }

    @Test
    fun `line breaks and runs of spaces in a snippet become single spaces and the match is still marked`() {
        val text = "first line\r\nsecond   line with\tthe match here"

        val snippet = snippetAround(text, TextRange(35, 5), context = 30)

        assertEquals("…line second line with the match here", snippet.text)
        assertEquals("match", snippet.text.substring(snippet.match.start, snippet.match.end))
    }
}
