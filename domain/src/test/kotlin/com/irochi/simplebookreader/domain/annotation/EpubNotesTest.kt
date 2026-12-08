package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.reading.EpubLocation
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EpubNotesTest {
    private fun marked(id: String, progress: Float, text: String, note: String? = null, chapter: String? = null) =
        EpubHighlight(id, EpubLocation("{\"p\":$progress}", progress), text, HighlightColor.YELLOW, note, chapter, 1L)

    private val highlights = listOf(
        marked("c", 0.70f, "A third passage", chapter = "Chapter 2"),
        marked("a", 0.10f, "The first passage", note = "Remember this", chapter = "Chapter 1"),
        marked("b", 0.20f, "A second <b>passage</b> & more", chapter = "Chapter 1"),
        marked("d", 0.90f, "Loose words"),
    )

    @Test
    fun `a highlight has an id and some marked text`() {
        assertThrows(IllegalArgumentException::class.java) { marked(" ", 0.1f, "text") }
        assertThrows(IllegalArgumentException::class.java) { marked("x", 0.1f, "  ") }
    }

    @Test
    fun `the notes of a book are gathered by chapter in the order of the book as markdown`() {
        val expected = """
            |# My Book
            |
            |## Chapter 1
            |
            |> The first passage
            |
            |Remember this
            |
            |> A second <b>passage</b> & more
            |
            |## Chapter 2
            |
            |> A third passage
            |
            |> Loose words
            |
        """.trimMargin()

        assertEquals(expected, notesAsMarkdown("My Book", highlights))
    }

    @Test
    fun `a line break inside a marked passage stays inside its quote in markdown`() {
        val markdown = notesAsMarkdown("B", listOf(marked("a", 0.1f, "first line\nsecond line", chapter = "C")))

        assertTrue(markdown.contains("> first line\n> second line"), markdown)
    }

    @Test
    fun `the notes of a book as a web page keep the same order and cannot be broken by what was marked`() {
        val html = notesAsHtml("My <Book>", highlights)

        assertTrue(html.startsWith("<!DOCTYPE html>"), html)
        assertTrue(html.contains("<title>My &lt;Book&gt;</title>"), html)
        assertTrue(html.contains("<blockquote>A second &lt;b&gt;passage&lt;/b&gt; &amp; more</blockquote>"), html)
        assertTrue(html.contains("<p>Remember this</p>"), html)
        val order = listOf("The first passage", "A second", "A third passage", "Loose words").map(html::indexOf)
        assertEquals(order.sorted(), order)
        assertEquals(2, Regex("<h2>").findAll(html).count(), "one heading per chapter, none for words with no chapter")
    }

    @Test
    fun `a book with nothing marked gives a page with only its title`() {
        assertEquals("# Empty\n", notesAsMarkdown("Empty", emptyList()))
        assertTrue(notesAsHtml("Empty", emptyList()).contains("<h1>Empty</h1>"))
    }

    @Test
    fun `the six colours are the ones other readers understand`() {
        assertEquals(
            listOf("pink", "orange", "yellow", "green", "blue", "purple"),
            HighlightColor.entries.map { it.standardName },
        )
        assertEquals(HighlightColor.GREEN, HighlightColor.ofStandardName("green"))
        assertEquals(HighlightColor.YELLOW, HighlightColor.ofStandardName("teal"), "an unknown colour becomes yellow")
    }
}
