package com.irochi.simplebookreader.app

import androidx.compose.runtime.mutableStateOf
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.reader.Annotating
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.ToolMemory
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The eraser that takes only part of a line, and the tool annotating begins with. */
@OptIn(ExperimentalCoroutinesApi::class)
class EraserAndToolMemoryTest {
    private val book = BookId("b1")
    private val page = PageIndex(0)
    private val journal = InMemoryJournal()
    private val file = FakeAnnotationFile()
    private val pens = InMemoryPens()

    /** Remembers one tool and its book, as storage does. */
    private class Tools(var book: BookId? = null, var tool: String? = null) : ToolMemory {
        override suspend fun lastIn(book: BookId): String? = tool.takeIf { this.book == book }

        override suspend fun keep(book: BookId, tool: String) {
            this.book = book
            this.tool = tool
        }
    }

    private val tools = Tools()

    private fun desk(of: BookId = book) =
        AnnotationDesk(of, journal, file, CoroutineScope(UnconfinedTestDispatcher()), pens, tools)

    private fun line(y: Float) = PageAnnotation.Ink(
        page,
        Stroke(listOf(PagePoint(0.1f, y), PagePoint(0.9f, y)), InkColor(-16777216), 0.004f, PenKind.PEN),
    )

    private val long = line(0.2f)
    private val other = line(0.6f)

    private fun pending(desk: AnnotationDesk) = desk.state.value.drafts.pending

    private fun ends(desk: AnnotationDesk) =
        pending(desk).filterIsInstance<PageAnnotation.Ink>().map { ink ->
            ink.stroke.points.map { Math.round(it.x * 100) / 100f }
        }

    @Test
    fun `an eraser that cuts takes out only the part of a waiting line it passes over`() {
        pens.kept.value = Pens(eraserCuts = true)
        val desk = desk()
        desk.drew(long)

        desk.eraseAt(page, PagePoint(0.5f, 0.2f), pageAspect = 1f)

        assertEquals(2, pending(desk).size, "the two ends are left: ${ends(desk)}")
        assertTrue(ends(desk)[0].last() < 0.5f && ends(desk)[1].first() > 0.5f)
        assertEquals(pending(desk), journal.kept[book], "what is left is written down at once")
    }

    @Test
    fun `the eraser takes the whole line until the reader chooses the cutting one`() {
        val desk = desk()
        desk.drew(long)

        desk.eraseAt(page, PagePoint(0.5f, 0.2f), pageAspect = 1f)

        assertEquals(emptyList<PageAnnotation>(), pending(desk))
    }

    @Test
    fun `a whole pass of the cutting eraser is taken back by one undo`() {
        pens.kept.value = Pens(eraserCuts = true)
        val desk = desk()
        desk.drew(long)
        desk.drew(other)

        desk.eraseAt(page, PagePoint(0.3f, 0.2f), pageAspect = 1f, starts = true)
        desk.eraseAt(page, PagePoint(0.7f, 0.2f), pageAspect = 1f, starts = false)
        desk.eraseAt(page, PagePoint(0.5f, 0.6f), pageAspect = 1f, starts = false)

        assertEquals(5, pending(desk).size, "three pieces of one line and two of the other: ${ends(desk)}")
        desk.undo()
        assertEquals(setOf(long, other), pending(desk).toSet())
    }

    @Test
    fun `the next pass is a step of its own even when the one before touched nothing at first`() {
        pens.kept.value = Pens(eraserCuts = true)
        val desk = desk()
        desk.drew(long)
        desk.drew(other)
        desk.eraseAt(page, PagePoint(0.5f, 0.2f), pageAspect = 1f, starts = true)

        // The second pass lands on empty paper and reaches the other line only as it moves on.
        desk.eraseAt(page, PagePoint(0.5f, 0.4f), pageAspect = 1f, starts = true)
        desk.eraseAt(page, PagePoint(0.5f, 0.6f), pageAspect = 1f, starts = false)
        desk.undo()

        assertEquals(3, pending(desk).size, "only the second pass is taken back: ${ends(desk)}")
        assertTrue(other in pending(desk))
    }

    @Test
    fun `cutting a line of the file's own hides it and leaves the pieces as the reader's`() {
        pens.kept.value = Pens(eraserCuts = true)
        file.inFile += long
        val desk = desk()
        val before = desk.state.value.fileRevision

        desk.eraseAt(page, PagePoint(0.5f, 0.2f), pageAspect = 1f)

        assertEquals(emptyList<PageAnnotation>(), file.shown)
        assertEquals(listOf<PageAnnotation>(long), file.inFile, "the file itself is not written to")
        assertEquals(2, pending(desk).size)
        assertTrue(desk.state.value.fileRevision > before, "the page is drawn again without the line")
        desk.undo()
        assertEquals(listOf(long), pending(desk), "undo draws the whole line again")
    }

    @Test
    fun `a note under the cutting eraser goes as a whole`() {
        pens.kept.value = Pens(eraserCuts = true)
        val note = PageAnnotation.Note(page, PagePoint(0.5f, 0.5f), "words")
        val desk = desk()
        desk.drew(note)

        desk.eraseAt(page, PagePoint(0.51f, 0.51f), pageAspect = 1f)

        assertEquals(emptyList<PageAnnotation>(), pending(desk))
    }

    @Test
    fun `annotating begins with the pen in a book not annotated last`() {
        assertEquals(Tool.PEN, desk().state.value.startingTool)

        tools.book = BookId("another")
        tools.tool = Tool.HIGHLIGHTER.name

        assertEquals(Tool.PEN, desk().state.value.startingTool)
    }

    @Test
    fun `the tool last in hand in this book is the one to begin with, also after the app was closed`() {
        val desk = desk()
        desk.pick(Tool.ERASER)
        assertEquals(Tool.ERASER, desk.state.value.startingTool, "at once, for the next time the tools are taken out")

        assertEquals(Tool.ERASER, desk().state.value.startingTool, "and for a desk made anew, as after a restart")
        assertEquals(Tool.PEN, desk(BookId("another")).state.value.startingTool)
    }

    @Test
    fun `putting the tool down is not remembered as a tool`() {
        val desk = desk()
        desk.pick(Tool.HIGHLIGHTER)

        desk.pick(Tool.NONE)

        assertEquals(Tool.NONE, desk.state.value.tool)
        assertEquals(Tool.HIGHLIGHTER, desk.state.value.startingTool)
        assertEquals(Tool.HIGHLIGHTER.name, tools.tool)
    }

    @Test
    fun `a name that is no tool to begin with gives the pen`() {
        tools.book = book
        tools.tool = "SOMETHING A LATER VERSION WROTE"
        assertEquals(Tool.PEN, desk().state.value.startingTool)

        tools.tool = Tool.NONE.name
        assertEquals(Tool.PEN, desk().state.value.startingTool)
    }

    @Test
    fun `annotating that went on when the screen was made anew goes on with the tool that was in hand`() = runTest {
        desk().pick(Tool.SELECT)
        // The screen is turned: the desk is made anew, and that the reader was annotating is all that is left.
        val anew = desk()
        val annotating = Annotating(anew, mutableStateOf(true))

        annotating.goOn()

        assertEquals(Tool.SELECT, anew.state.value.tool)
    }

    @Test
    fun `reading when the screen is made anew, no tool comes into hand`() = runTest {
        desk().pick(Tool.SELECT)
        val anew = desk()

        Annotating(anew, mutableStateOf(false)).goOn()

        assertEquals(Tool.NONE, anew.state.value.tool)
    }

    @Test
    fun `a tool already in hand is left there`() = runTest {
        val desk = desk()
        val annotating = Annotating(desk, mutableStateOf(false))
        annotating.start()
        desk.pick(Tool.ERASER)

        annotating.goOn()

        assertEquals(Tool.ERASER, desk.state.value.tool)
    }
}
