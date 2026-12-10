package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.epub.EpubInkViewModel
import com.irochi.simplebookreader.app.epub.InkTool
import com.irochi.simplebookreader.app.epub.MarkStamp
import com.irochi.simplebookreader.domain.annotation.DrawnOnScreen
import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.InkSpot
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EpubInkViewModelTest {
    private val book = BookId("e1")
    private val store = InMemoryEpubInks()
    private val pens = InMemoryPens()
    private val pages = FakeInkPages()
    private var made = 0
    private val blue = InkColor(0xFF1447FF.toInt())

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun ink() = EpubInkViewModel(book, store, pens, MarkStamp(newId = { "i${++made}" }, now = { 42L }))

    private fun line(vararg through: Pair<Float, Float>) =
        DrawnOnScreen(through.toList(), blue, width = 4f, seeThrough = false)

    @Test
    fun `drawing is off until the reader begins and the pen is in hand first`() {
        val ink = ink()
        assertFalse(ink.state.value.on)
        assertEquals(InkTool.PEN, ink.state.value.tool)

        ink.start()
        ink.pick(InkTool.ERASER)
        assertTrue(ink.state.value.on)
        assertEquals(InkTool.ERASER, ink.state.value.tool)

        ink.finish()
        assertFalse(ink.state.value.on)
    }

    @Test
    fun `a line is tied to the letter nearest its middle and kept`() {
        val ink = ink()

        ink.drew(line(100f to 200f, 140f to 190f), pages)

        assertEquals(listOf(120f to 195f), pages.lettersAsked)
        val kept = store.kept(book).single()
        assertEquals("i1", kept.id)
        assertEquals(listOf(InkSpot(0f, 0f), InkSpot(2f, -0.5f)), kept.spots)
        assertEquals(0.2f, kept.width, 0.0001f)
        assertEquals(42L, kept.createdAt)
        assertEquals(listOf(kept), ink.state.value.lines)
        assertEquals(1, ink.state.value.undoable)
    }

    @Test
    fun `where the pages have no text to tie a line to nothing is kept`() {
        pages.letter = null
        val ink = ink()

        ink.drew(line(100f to 200f), pages)

        assertTrue(store.kept(book).isEmpty())
        assertEquals(0, ink.state.value.undoable)
    }

    @Test
    fun `the last line drawn can be taken back, one after another, until drawing is over`() {
        val ink = ink()
        ink.drew(line(1f to 1f), pages)
        ink.drew(line(2f to 2f), pages)
        ink.drew(line(3f to 3f), pages)

        ink.undo()
        assertEquals(listOf("i1", "i2"), store.kept(book).map { it.id })
        assertEquals(2, ink.state.value.undoable)

        ink.finish()
        ink.undo()
        assertEquals(listOf("i1", "i2"), store.kept(book).map { it.id }, "what was drawn before stays")
        assertEquals(0, ink.state.value.undoable)
    }

    @Test
    fun `the eraser takes every line under it and a line rubbed out cannot be taken back`() {
        val ink = ink()
        ink.drew(line(1f to 1f), pages)
        ink.drew(line(2f to 2f), pages)

        pages.under = setOf("i2")
        ink.rubbed(5f, 5f, reach = 20f, pages)
        assertEquals(listOf("i1"), store.kept(book).map { it.id })
        assertEquals(1, ink.state.value.undoable)

        pages.under = emptySet()
        ink.rubbed(5f, 5f, reach = 20f, pages)
        assertEquals(listOf("i1"), store.kept(book).map { it.id })
    }

    @Test
    fun `lines kept before are shown and those of other books are not`() {
        val before = EpubInk("old", checkNotNull(pages.letter).location, listOf(InkSpot(0f, 0f)), blue, 0.1f, false, 1L)
        kotlinx.coroutines.runBlocking {
            store.add(book, before)
            store.add(BookId("other"), before.copy(id = "elsewhere"))
        }

        val ink = ink()

        assertEquals(listOf(before), ink.state.value.lines)
        ink.undo()
        assertEquals(listOf(before), store.kept(book), "only lines drawn this time are taken back")
    }

    @Test
    fun `a line looks as the pen or highlighter chosen for PDFs has it, and the eraser draws none`() {
        val ink = ink()
        val red = Nib(InkColor(0xFFFF0000.toInt()), size = 40)
        kotlinx.coroutines.runBlocking { pens.save(pens.kept.value.with(PenKind.PEN, red)) }

        val pen = checkNotNull(ink.state.value.lineOn(pageWidth = 1000f))
        assertEquals(0xFFFF0000.toInt(), pen.argb)
        assertEquals(10f, pen.width, 0.001f)
        assertFalse(pen.seeThrough)

        ink.pick(InkTool.MARKER)
        val marker = checkNotNull(ink.state.value.lineOn(pageWidth = 1000f))
        assertTrue(marker.seeThrough)
        assertEquals(30f, marker.width, 0.001f)

        ink.pick(InkTool.ERASER)
        assertNull(ink.state.value.lineOn(pageWidth = 1000f))
    }
}
