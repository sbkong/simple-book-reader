package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.AnnotationJournal
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.SavedAnnotation
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.CompletableDeferred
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

    private fun scope() = CoroutineScope(UnconfinedTestDispatcher())

    private fun desk() = AnnotationDesk(book, journal, file, scope(), pens)

    private fun pending(desk: AnnotationDesk) = desk.state.value.drafts.pending

    @Test
    fun `what was drawn before the app was closed is waiting when the book opens again`() {
        journal.kept[book] = listOf(first)

        assertEquals(listOf(first), pending(desk()))
    }

    @Test
    fun `the pens are as they were last set and a new setting is kept for every book`() {
        val blue = Nib(InkColor(0xFF1447FF.toInt()), 16)
        val thickRed = Nib(InkColor(0xFFD32F2F.toInt()), 32)
        pens.kept.value = Pens().with(PenKind.PEN, blue)
        val desk = desk()
        assertEquals(blue, desk.state.value.pens.nibOf(PenKind.PEN))

        desk.set(Pens().with(PenKind.PEN, thickRed))

        assertEquals(Pens().with(PenKind.PEN, thickRed), desk.state.value.pens)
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

        assertEquals(emptyList<PageAnnotation>(), file.shown)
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

        assertEquals(emptyList<PageAnnotation>(), file.shown)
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
    fun `an annotation chosen from a list is hidden when it is the file's own and dropped when the reader drew it`() {
        file.inFile += first
        val desk = desk()
        desk.drew(second)
        val before = desk.state.value.fileRevision

        desk.erase(SavedAnnotation(0, first))
        desk.discard(second)

        assertEquals(emptyList<PageAnnotation>(), file.shown)
        assertEquals(listOf<PageAnnotation>(first), file.inFile, "the file itself is as it was")
        assertEquals(setOf(FileMark(PageIndex(0), 0)), journal.erased[book], "and it stays erased")
        assertEquals(emptyList<PageAnnotation>(), pending(desk))
        assertEquals(before + 1, desk.state.value.fileRevision, "the page is drawn again without it")
        desk.undo()
        desk.undo()
        assertEquals(setOf(first, second), pending(desk).toSet(), "both can be brought back")
    }

    @Test
    fun `dropping what the reader drew does not have the pages drawn again from the file`() {
        val desk = desk()
        desk.drew(first)
        val before = desk.state.value.fileRevision

        desk.discard(first)
        desk.eraseAt(PageIndex(0), PagePoint(0.9f, 0.9f), pageAspect = 1f)

        assertEquals(before, desk.state.value.fileRevision)
        assertEquals(null, journal.erased[book], "nothing of the file's was erased")
    }

    @Test
    fun `nothing is ever written into the book's file`() {
        val desk = desk()
        desk.pick(Tool.PEN)
        desk.drew(first)
        desk.drew(second)
        desk.pick(Tool.NONE)

        assertEquals(emptyList<PageAnnotation>(), file.inFile)
        assertEquals(listOf(first, second), pending(desk), "it all stays the reader's, to be undone at will")
        assertEquals(listOf(first, second), journal.kept[book])
        assertTrue(desk.state.value.drafts.canUndo)
    }

    @Test
    fun `what the reader erased of the file's own stays erased when the book opens again`() {
        file.inFile += first
        file.inFile += second
        journal.erased[book] = setOf(FileMark(PageIndex(0), 0))

        val desk = desk()

        assertEquals(listOf<PageAnnotation>(second), file.shown)
        assertEquals(1, desk.state.value.fileRevision, "pages drawn before this are drawn again")
        val untouched = AnnotationDesk(BookId("other"), journal, FakeAnnotationFile(), scope(), pens)
        assertEquals(0, untouched.state.value.fileRevision)
    }

    @Test
    fun `erasing a second one of the file's own keeps the first erased`() {
        file.inFile += first
        file.inFile += second
        val desk = desk()

        desk.erase(SavedAnnotation(1, second))
        desk.erase(SavedAnnotation(0, first))

        assertEquals(setOf(FileMark(PageIndex(0), 0), FileMark(PageIndex(0), 1)), journal.erased[book])
        assertEquals(setOf(FileMark(PageIndex(0), 0), FileMark(PageIndex(0), 1)), file.hidden)
    }

    @Test
    fun `what the reader gets in place of an erased one is written down before the erasing is`() {
        val steps = mutableListOf<String>()
        val watched = object : AnnotationJournal by journal {
            override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) {
                steps += "wrote ${waiting.size}"
                journal.replace(book, waiting)
            }

            override suspend fun hide(book: BookId, marks: Set<FileMark>) {
                steps += "erased ${marks.size}"
                journal.hide(book, marks)
            }
        }
        val old = PageAnnotation.Note(PageIndex(0), PagePoint(0.2f, 0.2f), "old words")
        file.inFile += old
        val desk = AnnotationDesk(book, watched, file, scope(), pens)

        desk.erase(SavedAnnotation(0, old), replacement = old.copy(text = "new words"))

        assertEquals(listOf("wrote 1", "erased 1"), steps)
    }

    @Test
    fun `settling ends only once everything drawn has been written down`() {
        val gate = CompletableDeferred<Unit>()
        val slow = object : AnnotationJournal by journal {
            override suspend fun replace(book: BookId, waiting: List<PageAnnotation>) {
                gate.await()
                journal.replace(book, waiting)
            }
        }
        val desk = AnnotationDesk(book, slow, file, scope(), pens)
        desk.drew(first)

        val settled = desk.settled()
        assertFalse(settled.isCompleted, "the line is still on its way to the journal")

        gate.complete(Unit)
        assertTrue(settled.isCompleted)
        assertEquals(listOf(first), journal.kept[book])
    }
}
