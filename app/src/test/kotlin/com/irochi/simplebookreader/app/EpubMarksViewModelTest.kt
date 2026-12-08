package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.MarkStamp
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EpubMarksViewModelTest {
    private val book = BookId("e1")
    private val store = InMemoryEpubHighlights()
    private var made = 0
    private val early = EpubLocation("c1.xhtml", 0.1f)
    private val late = EpubLocation("c2.xhtml", 0.8f)

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun marks() = EpubMarksViewModel(book, store, MarkStamp(newId = { "h${++made}" }, now = { 42L }))

    @Test
    fun `a book's kept highlights are shown from front to back and nothing is open`() = runTest {
        store.add(book, EpubHighlight("b", late, "later words", HighlightColor.BLUE, null, null, 1L))
        store.add(book, EpubHighlight("a", early, "early words", HighlightColor.PINK, null, null, 2L))
        store.add(BookId("other"), EpubHighlight("x", early, "elsewhere", HighlightColor.PINK, null, null, 3L))

        val state = marks().state.value

        assertEquals(listOf("a", "b"), state.highlights.map { it.id })
        assertNull(state.editing)
    }

    @Test
    fun `selected words become a yellow highlight that is kept`() {
        val marks = marks()

        marks.marked(MarkedText(early, "some words", "Chapter 1", wantsNote = false))

        val expected = EpubHighlight("h1", early, "some words", HighlightColor.YELLOW, null, "Chapter 1", 42L)
        assertEquals(listOf(expected), store.kept(book))
        assertEquals(listOf(expected), marks.state.value.highlights)
        assertNull(marks.state.value.editing, "a plain highlight does not ask for anything more")
    }

    @Test
    fun `asking for a note highlights the words and opens them for writing`() {
        val marks = marks()

        marks.marked(MarkedText(early, "some words", null, wantsNote = true))
        assertEquals("h1", marks.state.value.editing?.id)

        marks.write("  what I think  ")
        assertEquals("what I think", store.kept(book).single().note)

        marks.write("   ")
        assertNull(store.kept(book).single().note, "an empty note is no note")

        marks.doneEditing()
        assertNull(marks.state.value.editing)
    }

    @Test
    fun `a tapped highlight can be recoloured and new highlights take the colour chosen last`() {
        val marks = marks()
        marks.marked(MarkedText(early, "first", null, wantsNote = false))

        marks.edit("h1")
        marks.paint(HighlightColor.GREEN)
        marks.doneEditing()
        marks.marked(MarkedText(late, "second", null, wantsNote = false))

        assertEquals(listOf(HighlightColor.GREEN, HighlightColor.GREEN), marks.state.value.highlights.map { it.color })
    }

    @Test
    fun `changes with nothing open change nothing`() {
        val marks = marks()
        marks.marked(MarkedText(early, "first", null, wantsNote = false))

        marks.write("stray")
        marks.edit("no-such-highlight")
        marks.write("stray")

        assertNull(store.kept(book).single().note)
        assertNull(marks.state.value.editing)
    }

    @Test
    fun `a removed highlight is forgotten and no longer open`() {
        val marks = marks()
        marks.marked(MarkedText(early, "first", null, wantsNote = true))
        marks.marked(MarkedText(late, "second", null, wantsNote = false))

        marks.remove(marks.state.value.highlights.first())

        assertEquals(listOf("h2"), store.kept(book).map { it.id })
        assertNull(marks.state.value.editing)
    }
}
