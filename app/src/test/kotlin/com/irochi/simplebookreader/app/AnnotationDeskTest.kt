package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PenColor
import com.irochi.simplebookreader.domain.annotation.PenWidth
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AnnotationDeskTest {
    private val book = BookId("b1")
    private val journal = InMemoryJournal()
    private val file = FakeAnnotationFile()

    private fun line(page: Int, y: Float) = PageAnnotation.Ink(
        PageIndex(page),
        Stroke(listOf(PagePoint(0.1f, y), PagePoint(0.5f, y)), InkColor(-16777216), 0.004f, PenKind.PEN),
    )

    private val first = line(0, 0.2f)
    private val second = line(0, 0.4f)

    private val pens = InMemoryPens()

    private fun desk() = AnnotationDesk(book, journal, file, CoroutineScope(UnconfinedTestDispatcher()), pens)

    private fun pending(desk: AnnotationDesk) = desk.state.value.drafts.pending

    @Test
    fun `what was drawn before the app was closed is waiting when the book opens again`() {
        journal.kept[book] = listOf(first)

        assertEquals(listOf(first), pending(desk()))
    }

    @Test
    fun `the pens are as they were last set and a new setting is kept for every book`() {
        pens.kept.value = Pens(penColor = PenColor.BLUE)
        val desk = desk()
        assertEquals(PenColor.BLUE, desk.state.value.pens.penColor)

        desk.set(Pens(penColor = PenColor.RED, penWidth = PenWidth.THICK))

        assertEquals(Pens(penColor = PenColor.RED, penWidth = PenWidth.THICK), desk.state.value.pens)
        assertEquals(desk.state.value.pens, pens.kept.value)
        assertEquals(desk.state.value.pens, desk().state.value.pens)
    }

    @Test
    fun `no tool is in hand until one is picked`() {
        val desk = desk()
        assertEquals(Tool.NONE, desk.state.value.tool)

        desk.pick(Tool.PEN)

        assertEquals(Tool.PEN, desk.state.value.tool)
    }

    @Test
    fun `everything drawn is written down at once so it cannot be lost`() {
        val desk = desk()

        desk.drew(first)
        desk.drew(second)

        assertEquals(listOf(first, second), pending(desk))
        assertEquals(listOf(first, second), journal.kept[book])
    }

    @Test
    fun `undo and redo change what is waiting`() {
        val desk = desk()
        desk.drew(first)
        desk.drew(second)

        desk.undo()
        assertEquals(listOf(first), journal.kept[book])
        assertTrue(desk.state.value.drafts.canRedo)

        desk.redo()
        assertEquals(listOf(first, second), journal.kept[book])
    }

    @Test
    fun `the eraser removes the stroke it touches that is still waiting`() {
        val desk = desk()
        desk.drew(first)
        desk.drew(second)

        desk.eraseAt(PageIndex(0), PagePoint(0.3f, 0.2f), pageAspect = 1f)

        assertEquals(listOf(second), pending(desk))
        assertEquals(listOf(second), journal.kept[book])
    }

    @Test
    fun `the eraser removes a stroke already in the file and undo draws it again`() {
        file.inFile += first
        val desk = desk()
        val before = desk.state.value.fileRevision

        desk.eraseAt(PageIndex(0), PagePoint(0.3f, 0.2f), pageAspect = 1f)

        assertEquals(emptyList<PageAnnotation>(), file.inFile)
        assertTrue(desk.state.value.fileRevision > before, "pages are redrawn after the file changes")

        desk.undo()
        assertEquals(listOf(first), pending(desk))
    }

    @Test
    fun `the eraser does nothing where there is nothing`() {
        file.inFile += first
        val desk = desk()
        desk.drew(second)

        desk.eraseAt(PageIndex(0), PagePoint(0.3f, 0.8f), pageAspect = 1f)
        desk.eraseAt(PageIndex(1), PagePoint(0.3f, 0.2f), pageAspect = 1f)

        assertEquals(listOf(first), file.inFile)
        assertEquals(listOf(second), pending(desk))
    }

    @Test
    fun `a saved note given other words is changed in one step and one undo brings the old words back`() {
        val old = PageAnnotation.Note(PageIndex(0), PagePoint(0.2f, 0.2f), "old words")
        val new = old.copy(text = "new words")
        file.inFile += old
        val desk = desk()

        desk.erase(SavedAnnotation(0, old), replacement = new)

        assertEquals(emptyList<PageAnnotation>(), file.inFile)
        assertEquals(listOf(new), pending(desk))
        assertEquals(listOf(new), journal.kept[book], "the new words are written down at once")
        desk.undo()
        assertEquals(listOf(old), pending(desk), "one undo: the new note is gone and the old one waits again")
    }

    @Test
    fun `a waiting note given other words is changed in one step too`() {
        val old = PageAnnotation.Note(PageIndex(0), PagePoint(0.2f, 0.2f), "old words")
        val new = old.copy(text = "new words")
        val desk = desk()
        desk.drew(old)

        desk.discard(old, replacement = new)

        assertEquals(listOf(new), pending(desk))
        desk.undo()
        assertEquals(listOf(old), pending(desk))
    }

    @Test
    fun `an annotation chosen from a list is erased from the file or dropped from what is waiting`() {
        file.inFile += first
        val desk = desk()
        desk.drew(second)
        val before = desk.state.value.fileRevision

        desk.erase(SavedAnnotation(0, first))
        desk.discard(second)

        assertEquals(emptyList<PageAnnotation>(), file.inFile)
        assertEquals(emptyList<PageAnnotation>(), pending(desk))
        assertTrue(desk.state.value.fileRevision > before)
        desk.undo()
        desk.undo()
        assertEquals(setOf(first, second), pending(desk).toSet(), "both can be brought back")
    }

    @Test
    fun `saving puts what is waiting into the file and redraws the pages`() {
        val desk = desk()
        desk.drew(first)
        val before = desk.state.value.fileRevision

        desk.save()

        assertEquals(listOf(first), file.inFile)
        assertEquals(emptyList<PageAnnotation>(), pending(desk))
        assertEquals(emptyList<PageAnnotation>(), journal.kept[book])
        assertFalse(desk.state.value.drafts.canUndo)
        assertTrue(desk.state.value.fileRevision > before)
    }

    @Test
    fun `when the file cannot be written everything keeps waiting`() {
        file.writable = false
        val desk = desk()
        desk.drew(first)

        desk.save()

        assertEquals(listOf(first), pending(desk))
        assertEquals(listOf(first), journal.kept[book])
        assertTrue(desk.state.value.saveFailed)

        file.writable = true
        desk.save()
        assertEquals(listOf(first), file.inFile)
        assertFalse(desk.state.value.saveFailed)
    }
}
