package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Erasable
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Loop
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Shift
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.covers
import com.irochi.simplebookreader.domain.annotation.moved
import com.irochi.simplebookreader.domain.annotation.recoloured
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Picking lines out and changing them together, and the tools that touch up what is on a page. */
@OptIn(ExperimentalCoroutinesApi::class)
class SelectionAndTouchUpsTest {
    private val book = BookId("b1")
    private val page = PageIndex(0)
    private val journal = InMemoryJournal()
    private val file = FakeAnnotationFile()
    private val pens = InMemoryPens()
    private val plainTape = Pens(more = MoreTools(tapePattern = null))
    private val red = InkColor(0xFFD32F2F.toInt())
    private val green = InkColor(0xFF388E3C.toInt())

    private fun desk() = AnnotationDesk(book, journal, file, CoroutineScope(UnconfinedTestDispatcher()), pens)

    private fun line(y: Float, from: Float = 0.2f, to: Float = 0.4f, on: PageIndex = page) = PageAnnotation.Ink(
        on,
        Stroke(listOf(PagePoint(from, y), PagePoint(to, y)), InkColor(-16777216), 0.004f, PenKind.PEN),
    )

    private val upper = line(0.2f)
    private val lower = line(0.6f)
    private val wide = line(0.3f, from = 0.1f, to = 0.9f)
    private val aroundTop = Loop.box(PagePoint(0.1f, 0.1f), PagePoint(0.5f, 0.4f))

    private fun pending(desk: AnnotationDesk) = desk.state.value.drafts.pending

    private fun picked(desk: AnnotationDesk) = desk.state.value.selection

    private fun strokeOf(annotation: PageAnnotation) = (annotation as PageAnnotation.Ink).stroke

    @Test
    fun `a loop picks the lines inside it on its page and nothing elsewhere`() {
        val desk = desk()
        listOf(upper, lower, line(0.2f, on = PageIndex(3))).forEach(desk::drew)

        desk.selecting.select(page, aroundTop)

        assertEquals(listOf<PageAnnotation>(upper), picked(desk)?.all)
        assertEquals(page, picked(desk)?.page)
    }

    @Test
    fun `a line partly inside the loop is picked only when the reader wants those too`() {
        val desk = desk()
        desk.drew(wide)

        desk.selecting.select(page, aroundTop)
        assertEquals(listOf<PageAnnotation>(wide), picked(desk)?.all, "at first lines partly inside count")

        desk.set(Pens(more = MoreTools(partly = false)))
        desk.selecting.select(page, aroundTop)
        assertNull(picked(desk), "a loop that picks nothing leaves nothing picked")
    }

    @Test
    fun `everything on the page can be picked at once, the file's own lines as well, and notes are left out`() {
        val inFile = line(0.8f)
        file.inFile += inFile
        val desk = desk()
        desk.drew(upper)
        desk.drew(PageAnnotation.Note(page, PagePoint(0.5f, 0.5f), "not a line"))
        desk.drew(line(0.2f, on = PageIndex(1)))

        desk.selecting.selectAll(listOf(page))

        assertEquals(listOf<PageAnnotation>(upper, inFile), picked(desk)?.all)
        assertEquals(1, picked(desk)?.inFile?.size)
    }

    @Test
    fun `with two pages on screen everything is picked on the first that has lines`() {
        val desk = desk()
        val other = PageIndex(page.value + 1)
        desk.drew(line(0.3f, on = other))

        desk.selecting.selectAll(listOf(page, other))
        assertEquals(other, picked(desk)?.page)

        desk.drew(line(0.5f))
        desk.pick(Tool.SELECT)
        desk.selecting.selectAll(listOf(page, other))
        assertEquals(page, picked(desk)?.page)

        desk.selecting.selectAll(listOf(PageIndex(7)))
        assertNull(picked(desk))
    }

    @Test
    fun `what is picked is moved in one step and stays picked`() {
        val desk = desk()
        desk.drew(upper)
        desk.drew(lower)
        desk.selecting.selectAll(listOf(page))

        desk.selecting.change { it.moved(Shift(0.1f, 0.1f)) }

        val moved = listOf(upper.moved(Shift(0.1f, 0.1f)), lower.moved(Shift(0.1f, 0.1f)))
        assertEquals(moved, pending(desk))
        assertEquals(moved, picked(desk)?.all)
        assertEquals(moved, journal.kept[book], "written down at once")
        desk.undo()
        assertEquals(setOf(upper, lower), pending(desk).toSet(), "one undo brings both back")
        assertNull(picked(desk), "after an undo nothing is picked: what was picked may be gone")
    }

    @Test
    fun `one of the file's own lines that is changed becomes the reader's and the file's is hidden`() {
        val inFile = line(0.8f)
        file.inFile += inFile
        val desk = desk()
        desk.selecting.selectAll(listOf(page))
        val before = desk.state.value.fileRevision

        desk.selecting.change { it.recoloured(red) }

        assertEquals(listOf(inFile.recoloured(red)), pending(desk))
        assertEquals(emptyList<PageAnnotation>(), file.shown)
        assertEquals(setOf(FileMark(page, 0)), journal.erased[book])
        assertEquals(before + 1, desk.state.value.fileRevision)
        assertEquals(0, picked(desk)?.inFile?.size, "what is picked is the reader's now")
        desk.selecting.change { it.moved(Shift(0.05f, 0f)) }
        assertEquals(before + 1, desk.state.value.fileRevision, "the file is not gone to again")
    }

    @Test
    fun `what is picked is removed in one step`() {
        val desk = desk()
        listOf(upper, lower).forEach(desk::drew)
        desk.selecting.select(page, aroundTop)

        desk.selecting.delete()

        assertEquals(listOf<PageAnnotation>(lower), pending(desk))
        assertNull(picked(desk))
        desk.undo()
        assertEquals(setOf(upper, lower), pending(desk).toSet())
    }

    @Test
    fun `changing or removing does nothing while nothing is picked`() {
        val desk = desk()
        desk.drew(upper)

        desk.selecting.change { it.moved(Shift(0.1f, 0.1f)) }
        desk.selecting.delete()
        desk.selecting.copy()
        desk.selecting.paste(page, PagePoint(0.5f, 0.5f))

        assertEquals(listOf<PageAnnotation>(upper), pending(desk))
        assertEquals(emptyList<PageAnnotation>(), desk.state.value.clipboard)
    }

    @Test
    fun `what was copied is put down on another page around the spot chosen and is picked there`() {
        val desk = desk()
        desk.drew(upper)
        desk.selecting.selectAll(listOf(page))
        desk.selecting.copy()

        desk.selecting.paste(PageIndex(4), PagePoint(0.5f, 0.7f))

        val put = pending(desk).last() as PageAnnotation.Ink
        assertEquals(PageIndex(4), put.page)
        assertEquals(0.4f, put.stroke.points.first().x, 0.001f)
        assertEquals(0.6f, put.stroke.points.last().x, 0.001f)
        assertEquals(0.7f, put.stroke.points.first().y, 0.001f)
        assertEquals(listOf<PageAnnotation>(upper, put), pending(desk), "the one copied stays where it was")
        assertEquals(listOf<PageAnnotation>(put), picked(desk)?.all)
        assertEquals(PageIndex(4), picked(desk)?.page)
    }

    @Test
    fun `what is put down near the page's edge stays on the page`() {
        val desk = desk()
        desk.drew(wide)
        desk.selecting.selectAll(listOf(page))
        desk.selecting.copy()

        desk.selecting.paste(page, PagePoint(0.95f, 0.99f))

        val put = strokeOf(pending(desk).last())
        assertEquals(1f, put.points.last().x, 0.001f)
        assertEquals(0.2f, put.points.first().x, 0.001f)
    }

    @Test
    fun `cutting removes what is picked and keeps it to be put down again`() {
        val desk = desk()
        desk.drew(upper)
        desk.selecting.selectAll(listOf(page))

        desk.selecting.cut()

        assertEquals(emptyList<PageAnnotation>(), pending(desk))
        assertEquals(listOf<PageAnnotation>(upper), desk.state.value.clipboard)
        desk.selecting.clear()
        desk.selecting.copy()
        assertEquals(listOf<PageAnnotation>(upper), desk.state.value.clipboard, "copying nothing keeps what was copied")
    }

    @Test
    fun `nothing stays picked once another tool is taken or something is drawn`() {
        val desk = desk()
        desk.drew(upper)
        desk.pick(Tool.SELECT)
        desk.selecting.selectAll(listOf(page))
        desk.pick(Tool.SELECT)
        assertEquals(1, picked(desk)?.all?.size, "taking the selection tool again keeps it")

        desk.pick(Tool.PEN)
        assertNull(picked(desk))

        desk.selecting.selectAll(listOf(page))
        desk.drew(lower)
        assertNull(picked(desk))

        desk.selecting.selectAll(listOf(page))
        desk.selecting.clear()
        assertNull(picked(desk))
    }

    @Test
    fun `the style tool gives the line it touches its colour and thickness and a whole pass is one step`() {
        pens.kept.value = Pens(more = MoreTools(style = Nib(green, 32)))
        val desk = desk()
        listOf(upper, lower).forEach(desk::drew)

        desk.touchUps.restyleAt(page, PagePoint(0.3f, 0.2f), pageAspect = 1f, starts = true)
        desk.touchUps.restyleAt(page, PagePoint(0.3f, 0.21f), pageAspect = 1f, starts = false)
        desk.touchUps.restyleAt(page, PagePoint(0.3f, 0.6f), pageAspect = 1f, starts = false)

        assertEquals(2, pending(desk).size, "touching a line twice does not style it twice")
        assertTrue(pending(desk).all { strokeOf(it).color == green && strokeOf(it).widthOfPage == 0.008f })
        desk.undo()
        assertEquals(setOf(upper, lower), pending(desk).toSet(), "one undo takes the whole pass back")
    }

    @Test
    fun `the style tool does nothing where there is no line and leaves notes alone`() {
        val note = PageAnnotation.Note(page, PagePoint(0.5f, 0.5f), "note")
        val desk = desk()
        desk.drew(note)

        desk.touchUps.restyleAt(page, PagePoint(0.9f, 0.9f), pageAspect = 1f)
        desk.touchUps.restyleAt(page, PagePoint(0.51f, 0.51f), pageAspect = 1f)

        assertEquals(listOf<PageAnnotation>(note), pending(desk))
    }

    @Test
    fun `a new pass of the style tool is a step of its own`() {
        val desk = desk()
        listOf(upper, lower).forEach(desk::drew)

        desk.touchUps.restyleAt(page, PagePoint(0.3f, 0.2f), pageAspect = 1f, starts = true)
        desk.touchUps.restyleAt(page, PagePoint(0.3f, 0.6f), pageAspect = 1f, starts = true)
        desk.undo()

        assertTrue(lower in pending(desk), "only the second pass is taken back")
        assertFalse(upper in pending(desk))
        assertEquals(MoreTools().style.color, strokeOf(pending(desk).first { it != lower }).color)
    }

    @Test
    fun `touching a tape turns it over and touching it again covers again`() {
        val desk = desk()
        val tape = PageAnnotation.Ink(page, plainTape.tape(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f))))
        desk.drew(tape)
        desk.drew(upper)
        assertTrue(desk.touchUps.tapeAt(page, PagePoint(0.5f, 0.51f), pageAspect = 1f))
        assertFalse(desk.touchUps.tapeAt(page, PagePoint(0.3f, 0.2f), pageAspect = 1f), "a pen line is not a tape")
        assertFalse(desk.touchUps.tapeAt(PageIndex(1), PagePoint(0.5f, 0.5f), pageAspect = 1f))

        desk.touchUps.flipTapeAt(page, PagePoint(0.5f, 0.51f), pageAspect = 1f)
        assertFalse(strokeOf(pending(desk).first { it != upper }).covers)

        desk.touchUps.flipTapeAt(page, PagePoint(0.5f, 0.5f), pageAspect = 1f)
        assertTrue(strokeOf(pending(desk).first { it != upper }).covers)

        desk.touchUps.flipTapeAt(page, PagePoint(0.3f, 0.2f), pageAspect = 1f)
        assertEquals(2, pending(desk).size, "touching a pen line turns nothing over")
        assertEquals(upper, pending(desk).first { it == upper })
    }

    @Test
    fun `tapes can be lifted for a while without turning any over`() {
        val desk = desk()
        val tape = PageAnnotation.Ink(page, plainTape.tape(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f))))
        desk.drew(tape)

        desk.touchUps.liftTapes(true)
        assertTrue(desk.state.value.tapesLifted)
        assertEquals(listOf<PageAnnotation>(tape), pending(desk))

        desk.touchUps.liftTapes(false)
        assertFalse(desk.state.value.tapesLifted)
    }

    @Test
    fun `every line on a page, or every tape, goes in one step and other pages are left alone`() {
        val tape = PageAnnotation.Ink(page, plainTape.tape(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f))))
        val note = PageAnnotation.Note(page, PagePoint(0.5f, 0.5f), "stays")
        val elsewhere = line(0.2f, on = PageIndex(2))
        val inFile = line(0.9f)
        file.inFile += inFile
        val desk = desk()
        listOf(upper, tape, note, elsewhere).forEach(desk::drew)

        desk.touchUps.clearTapes(page)
        assertEquals(listOf(upper, note, elsewhere), pending(desk))
        assertEquals(listOf<PageAnnotation>(inFile), file.shown, "no tape of the file's was there to hide")

        desk.touchUps.clearLines(page)
        assertEquals(listOf(note, elsewhere), pending(desk))
        assertEquals(emptyList<PageAnnotation>(), file.shown)
        desk.undo()
        val back = setOf(note, elsewhere, upper, inFile)
        assertEquals(back, pending(desk).toSet(), "one undo brings the page's lines back")

        val steps = desk.state.value.drafts
        desk.touchUps.clearTapes(PageIndex(7))
        assertEquals(steps, desk.state.value.drafts, "clearing an empty page is no step")
    }

    @Test
    fun `with two pages on the screen the lines of both go in one step and one undo brings both back`() {
        val beside = PageIndex(1)
        val onTheOther = line(0.3f, on = beside)
        val tapeThere = PageAnnotation.Ink(beside, plainTape.tape(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f))))
        val elsewhere = line(0.2f, on = PageIndex(2))
        val desk = desk()
        listOf(upper, onTheOther, tapeThere, elsewhere).forEach(desk::drew)

        desk.touchUps.clearTapes(listOf(page, beside))
        assertEquals(listOf(upper, onTheOther, elsewhere), pending(desk))

        desk.touchUps.clearLines(listOf(page, beside))
        assertEquals(listOf(elsewhere), pending(desk), "the page that is not on the screen is left alone")
        desk.undo()
        assertEquals(setOf(upper, onTheOther, elsewhere), pending(desk).toSet(), "one undo brings both back")
    }

    @Test
    fun `an eraser set to take only tapes or only highlighting passes over everything else`() {
        val tape = PageAnnotation.Ink(page, plainTape.tape(listOf(PagePoint(0.2f, 0.2f), PagePoint(0.4f, 0.2f))))
        val marker = PageAnnotation.Ink(page, Pens().highlighter(listOf(PagePoint(0.2f, 0.2f), PagePoint(0.4f, 0.2f))))
        pens.kept.value = Pens(more = MoreTools(erases = Erasable.TAPE))
        val desk = desk()
        listOf(tape, marker, upper).forEach(desk::drew)

        desk.eraseAt(page, PagePoint(0.3f, 0.2f), pageAspect = 1f)
        assertEquals(listOf(marker, upper), pending(desk), "the pen line on top is passed over")

        desk.set(Pens(more = MoreTools(erases = Erasable.HIGHLIGHTER)))
        desk.eraseAt(page, PagePoint(0.3f, 0.2f), pageAspect = 1f)
        assertEquals(listOf<PageAnnotation>(upper), pending(desk))

        desk.eraseAt(page, PagePoint(0.3f, 0.2f), pageAspect = 1f)
        assertEquals(listOf<PageAnnotation>(upper), pending(desk), "nothing of that kind is left there")
    }
}
