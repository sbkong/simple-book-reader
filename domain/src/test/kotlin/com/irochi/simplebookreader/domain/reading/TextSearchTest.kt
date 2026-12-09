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

    private fun found(text: String, query: String, spacing: Spacing = Spacing.AS_TYPED) =
        findMatches(text, query, spacing).map { text.substring(it.start, it.end) }

    private fun loosely(text: String, query: String) = found(text, query, Spacing.IGNORED)

    @Test
    fun `a word cut where the line ends is found and the match holds the line break`() {
        val page = "밑바닥부터 시작하는 딥러\n닝을 배운다. 딥러닝은 재미있다."

        val matches = findMatches(page, "딥러닝")

        assertEquals(listOf(TextRange(11, 4), TextRange(22, 3)), matches)
        assertEquals(listOf("딥러\n닝", "딥러닝"), found(page, "딥러닝"))
    }

    @Test
    fun `a space counts where it was typed and a missing one is not made up`() {
        assertEquals(listOf("강화 학습"), found("이번 장은 강화 학습을 다룬다", "강화 학습"))
        assertEquals(emptyList<String>(), found("이번 장은 강화 학습을 다룬다", "강화학습"))
        assertEquals(emptyList<String>(), found("a therapist", "the rapist"))
        assertEquals(listOf("the rapist"), found("the rapist", "The Rapist"))
        assertEquals(emptyList<String>(), found("딥러닝", "딥 러닝"))
    }

    @Test
    fun `several spaces in the book or in the search are one space`() {
        assertEquals(listOf("quick\tbrown"), found("the quick\tbrown fox", " quick  brown "))
        assertEquals(listOf("quick   brown"), found("the quick   brown fox", "quick brown"))
    }

    @Test
    fun `a line end is a space where the search has one and nothing where it has none`() {
        assertEquals(listOf("deep\r\n  learning"), found("about deep\r\n  learning today", "deep learning"))
        assertEquals(listOf("강화\n학습"), found("이번 장은 강화\n학습을 다룬다", "강화 학습"))
        assertEquals(listOf("강화\n학습"), found("이번 장은 강화\n학습을 다룬다", "강화학습"))
        assertEquals(listOf("lear\nning"), found("deep lear\nning is fun", "learning"))
        assertEquals(emptyList<String>(), found("deep\nlearning", "deep  x"))
    }

    @Test
    fun `a match neither starts nor ends on a line end and the next match follows it`() {
        assertEquals(listOf(TextRange(2, 1), TextRange(4, 1)), findMatches("a\nb\nb", "b"))
        assertEquals(listOf(TextRange(0, 3)), findMatches("a\nb\n", "ab"))
        assertEquals(listOf(TextRange(0, 3), TextRange(4, 3)), findMatches("a b a b", "a b"))
        assertEquals(emptyList<TextRange>(), findMatches("ab", "abc"))
        assertEquals(emptyList<TextRange>(), findMatches("a\n", "a b"))
    }

    @Test
    fun `with spacing ignored words are found however they are spaced in the book or in the search`() {
        assertEquals(listOf("deep\r\n  learning"), loosely("about deep\r\n  learning today", "deep learning"))
        assertEquals(listOf("밑바닥부터 시작"), loosely("밑바닥부터 시작하는", "밑바닥 부터시작"))
        assertEquals(listOf("딥 러 닝"), loosely("제목: 딥 러 닝 입문", "딥러닝"))
        assertEquals(listOf("therapist"), loosely("a therapist", "the rapist"))
        assertEquals(listOf(TextRange(0, 3), TextRange(4, 3)), findMatches("a a a a", "aa", Spacing.IGNORED))
    }

    @Test
    fun `a search made only of spaces finds nothing`() {
        assertEquals(emptyList<TextRange>(), findMatches("a b c", " \n\t "))
        assertEquals(emptyList<TextRange>(), findMatches("a b c", " \n\t ", Spacing.IGNORED))
    }

    @Test
    fun `korean written as separate letters is found by whole syllables and the other way round`() {
        val apart = "\u1112\u1161\u11AB\u1100\u1173\u11AF" // 한글, each syllable as three letters

        assertEquals(listOf(TextRange(3, apart.length)), findMatches("책: $apart 입문", "한글"))
        assertEquals(listOf(TextRange(0, 3)), findMatches(apart, "한"))
        assertEquals(listOf("한글"), found("한글 입문", apart))
    }

    @Test
    fun `an accent written after its letter belongs to that letter`() {
        assertEquals(listOf("cafe\u0301"), found("at the cafe\u0301 today", "café"))
        assertEquals(emptyList<String>(), found("at the cafe\u0301 today", "cafe "))
        assertEquals(listOf("café"), found("at the café", "cafe\u0301"))
    }

    @Test
    fun `characters made of two halves keep their places`() {
        val page = "\uD83D\uDCD6 책 \uD83D\uDCD6 읽기"

        assertEquals(listOf(TextRange(5, 5)), findMatches(page, "\uD83D\uDCD6 읽기"))
        assertEquals(listOf(TextRange(5, 5)), findMatches(page, "\uD83D\uDCD6읽기", Spacing.IGNORED))
        assertEquals(2, findMatches(page, "\uD83D\uDCD6").size)
    }

    @Test
    fun `matches do not overlap and one at the very end is found`() {
        assertEquals(listOf(TextRange(0, 2), TextRange(2, 2)), findMatches("aaaaa", "aa"))
        assertEquals(listOf(TextRange(4, 3)), findMatches("the end", "END"))
        assertEquals(listOf(TextRange(0, 1)), findMatches("x", "x"))
    }

    @Test
    fun `a word broken by a hyphen at the end of a line is found whole and with its hyphen`() {
        val page = "we study deep lear-\nning and well-\nknown ideas"

        assertEquals(listOf("lear-\nning"), found(page, "learning"))
        assertEquals(listOf("deep lear-\nning and"), found(page, "deep learning and"))
        assertEquals(listOf("well-\nknown"), found(page, "well-known"))
        assertEquals(listOf("well-\nknown"), found(page, "wellknown"))
        assertEquals(listOf("lear-\nning"), found(page, "learning", Spacing.IGNORED))
        assertEquals(emptyList<String>(), found(page, "lear ning"), "the hyphen joins; it is not a space")
    }

    @Test
    fun `a hyphen inside a line stays a hyphen`() {
        assertEquals(emptyList<String>(), found("a well-known idea", "wellknown"))
        assertEquals(listOf("well-known"), found("a well-known idea", "well-known"))
        assertEquals(listOf("-"), found("a - b", "-"))
        assertEquals(listOf("minus -\nthen"), found("minus -\nthen", "minus - then"))
    }

    @Test
    fun `marks that only say where a word may break are never part of the word`() {
        assertEquals(listOf("lear\u00ADning"), found("deep lear\u00ADning", "learning"))
        assertEquals(listOf("lear\u0002\nning"), found("deep lear\u0002\nning", "learning"))
        assertEquals(listOf("lear\uFFFEning"), found("deep lear\uFFFEning", "learning"))
        assertEquals(emptyList<String>(), found("\u00ADa", "\u00AD"), "nothing is found for a mark alone")
        assertEquals(listOf(TextRange(1, 1)), findMatches("\u00ADa", "a"))
    }
}
