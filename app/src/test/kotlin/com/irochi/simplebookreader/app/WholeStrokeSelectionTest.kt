package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Loop
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Shift
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.asOneStroke
import com.irochi.simplebookreader.domain.annotation.covers
import com.irochi.simplebookreader.domain.annotation.moved
import com.irochi.simplebookreader.domain.annotation.recoloured
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * A stroke drawn over two pages is one thing to the selection tool, the style tool and a tape's
 * turning over: what is done to the stretch on one page is done to the stretch on the other.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WholeStrokeSelectionTest {
    private val book = BookId("b1")
    private val left = PageIndex(2)
    private val right = PageIndex(3)
    private val journal = InMemoryJournal()
    private val pens = InMemoryPens()
    private val red = InkColor(0xFFD32F2F.toInt())

    private val file = FakeAnnotationFile()

    private fun desk() = AnnotationDesk(book, journal, file, CoroutineScope(UnconfinedTestDispatcher()), pens)

    private fun line(on: PageIndex, from: Float, to: Float, y: Float = 0.3f) = PageAnnotation.Ink(
        on,
        Stroke(listOf(PagePoint(from, y), PagePoint(to, y)), InkColor(-16777216), 0.004f, PenKind.PEN),
    )

    /** One stroke from the left page over the edge onto the right one, and back onto the left lower down. */
    private val stroke = listOf(line(left, 0.6f, 1f), line(right, 0f, 0.4f), line(left, 0.9f, 1f, y = 0.5f))
        .asOneStroke("s1")
    private val alone = line(left, 0.2f, 0.4f, y = 0.8f)
    private val elsewhere = line(right, 0.5f, 0.7f, y = 0.8f)
    private val aroundTheFirstStretch = Loop.box(PagePoint(0.5f, 0.2f), PagePoint(1f, 0.4f))

    private fun deskWithTheStroke() = desk().also { desk -> (stroke + alone + elsewhere).forEach(desk::drew) }

    private fun pending(desk: AnnotationDesk) = desk.state.value.drafts.pending

    private fun picked(desk: AnnotationDesk) = desk.state.value.selection

    private fun strokeOf(annotation: PageAnnotation) = (annotation as PageAnnotation.Ink).stroke

    @Test
    fun `picking one stretch picks the whole stroke, its other stretches here and on the page beside`() {
        val desk = deskWithTheStroke()

        desk.selecting.select(left, aroundTheFirstStretch)

        assertEquals(listOf(stroke[0], stroke[2]), picked(desk)?.drawn, "the stretch further down this page too")
        assertEquals(listOf(stroke[1]), picked(desk)?.beside)
        assertEquals(listOf(stroke[1]), picked(desk)?.besideOn(right))
        assertEquals(emptyList<PageAnnotation>(), picked(desk)?.besideOn(PageIndex(9)))
        assertEquals(stroke.toSet(), picked(desk)?.all?.toSet())
        assertEquals(0.6f, picked(desk)?.box?.left, "the box is round what is on the page picked on")
        assertFalse(picked(desk)!!.resizes, "a stroke that runs on over another page is not resized on this page alone")

        desk.selecting.select(left, Loop.box(PagePoint(0.1f, 0.7f), PagePoint(0.5f, 0.9f)))
        assertEquals(listOf<PageAnnotation>(alone), picked(desk)?.all, "a line on one page is picked as ever")
        assertTrue(picked(desk)!!.resizes)
    }

    @Test
    fun `one loop carried over two pages picks on both, on the first page that has something in it`() {
        val desk = deskWithTheStroke()
        val low = Loop.box(PagePoint(0f, 0.7f), PagePoint(1f, 0.9f))

        desk.selecting.selectAcross(listOf(left to low, right to low))
        assertEquals(left, picked(desk)?.page)
        assertEquals(listOf<PageAnnotation>(alone), picked(desk)?.drawn)
        assertEquals(listOf<PageAnnotation>(elsewhere), picked(desk)?.beside)

        desk.selecting.selectAcross(listOf(left to Loop.box(PagePoint(0f, 0f), PagePoint(0.1f, 0.1f)), right to low))
        assertEquals(right, picked(desk)?.page, "nothing in the loop on the page it began on")
        assertEquals(listOf<PageAnnotation>(elsewhere), picked(desk)?.all)

        val everything = Loop.box(PagePoint(0f, 0f), PagePoint(1f, 1f))
        desk.selecting.selectAcross(listOf(left to everything, right to everything))
        assertEquals(listOf(stroke[0], stroke[2], alone), picked(desk)?.drawn)
        assertEquals(listOf(stroke[1], elsewhere), picked(desk)?.beside, "a stretch picked twice over is there once")

        desk.selecting.selectAcross(listOf(left to Loop.box(PagePoint(0f, 0f), PagePoint(0.1f, 0.1f))))
        assertEquals(null, picked(desk))
    }

    @Test
    fun `a loop carried over two pages picks the file's own lines on both, and they go with what is picked`() {
        val ofTheFile = listOf(line(left, 0.1f, 0.3f, y = 0.9f), line(right, 0.1f, 0.3f, y = 0.9f))
        file.inFile += ofTheFile
        val desk = deskWithTheStroke()
        val low = Loop.box(PagePoint(0f, 0.7f), PagePoint(1f, 1f))

        desk.selecting.selectAcross(listOf(left to low, right to low))

        assertEquals(ofTheFile, picked(desk)?.inFile?.map { it.annotation }, "the one on the page beside as well")
        assertEquals(listOf(alone, ofTheFile[0]), picked(desk)?.here, "on the page itself only what lies on it")
        assertEquals(listOf(alone, ofTheFile[0], ofTheFile[1], elsewhere), picked(desk)?.all)
        assertEquals(0.1f, picked(desk)?.box?.left, "the box on the page is round what is picked on that page")
        assertFalse(picked(desk)!!.resizes, "some of it lies on another page")
        assertEquals(listOf<PageAnnotation>(alone), picked(desk)?.drawnOn(left), "the file's own are in the picture")
        assertEquals(listOf<PageAnnotation>(elsewhere), picked(desk)?.drawnOn(right))

        desk.selecting.delete()

        assertEquals(emptyList<PageAnnotation>(), file.shown, "the file's own lines on both pages are hidden")
        assertEquals(stroke, pending(desk))
        desk.undo()
        val back = (stroke + alone + elsewhere + ofTheFile).toSet()
        assertEquals(back, pending(desk).toSet(), "and come back as the reader's")
    }

    @Test
    fun `what is picked gives way to what a drag made of it, in one step, and that is picked from then on`() {
        val desk = deskWithTheStroke()
        desk.selecting.select(left, Loop.box(PagePoint(0.1f, 0.7f), PagePoint(0.5f, 0.9f)))
        val was = picked(desk)!!
        val made = listOf(line(left, 0.9f, 1f, y = 0.8f), line(right, 0f, 0.1f, y = 0.8f)).asOneStroke("s2")

        desk.selecting.becomes(was, made)

        assertEquals((stroke + elsewhere + made).toSet(), pending(desk).toSet())
        assertEquals(made.take(1), picked(desk)?.drawn)
        assertEquals(made.drop(1), picked(desk)?.beside, "the stretch that came to lie on the page beside")

        desk.selecting.becomes(was, emptyList())
        assertEquals((stroke + elsewhere + made).toSet(), pending(desk).toSet(), "what is picked is no longer that")

        val onTheRight = made.drop(1).map { it.moved(Shift(0.5f, 0f)) }
        desk.selecting.becomes(picked(desk)!!, onTheRight)
        assertEquals(right, picked(desk)?.page, "held on the page it has all gone to")
        assertEquals(onTheRight, picked(desk)?.drawn)

        desk.selecting.becomes(picked(desk)!!, emptyList())
        assertEquals(null, picked(desk), "nothing is left of it")
        desk.undo()
        desk.undo()
        desk.undo()
        assertEquals((stroke + alone + elsewhere).toSet(), pending(desk).toSet(), "each was one step")
    }

    @Test
    fun `everything on a page picked at once takes the strokes that run on with it`() {
        val desk = deskWithTheStroke()

        desk.selecting.selectAll(listOf(left, right))

        assertEquals(left, picked(desk)?.page, "the first of the pages on screen that has lines")
        assertEquals(listOf(stroke[0], stroke[2], alone), picked(desk)?.drawn)
        assertEquals(listOf(stroke[1]), picked(desk)?.beside, "but not the line that is the other page's own")
    }

    @Test
    fun `removing what is picked removes the whole stroke and one undo brings all of it back`() {
        val desk = deskWithTheStroke()
        desk.selecting.select(left, aroundTheFirstStretch)

        desk.selecting.delete()

        assertEquals(listOf(alone, elsewhere), pending(desk))
        assertEquals(listOf(alone, elsewhere), journal.kept[book], "written down at once")
        desk.undo()
        assertEquals((stroke + alone + elsewhere).toSet(), pending(desk).toSet())
    }

    @Test
    fun `a new colour is given to the whole stroke, which stays picked whole`() {
        val desk = deskWithTheStroke()
        desk.selecting.select(left, aroundTheFirstStretch)

        desk.selecting.change { it.recoloured(red) }

        val inRed = stroke.map { it.recoloured(red) }
        assertEquals((inRed + alone + elsewhere).toSet(), pending(desk).toSet())
        assertEquals(listOf(inRed[0], inRed[2]), picked(desk)?.drawn)
        assertEquals(listOf(inRed[1]), picked(desk)?.beside)
        desk.undo()
        assertEquals((stroke + alone + elsewhere).toSet(), pending(desk).toSet(), "one undo for the whole stroke")
    }

    @Test
    fun `the whole stroke moves as far as every stretch can go on its own page`() {
        val desk = deskWithTheStroke()
        desk.selecting.select(left, aroundTheFirstStretch)

        val shift = picked(desk)!!.shiftWithin(0.2f, 0.1f)
        desk.selecting.change { it.moved(shift) }

        assertEquals(0f, shift.dx, 0.0001f, "it lies against the edge between the pages on both")
        assertEquals(0.1f, shift.dy, 0.0001f)
        val moved = stroke.map { it.moved(Shift(shift.dx, 0.1f)) }
        assertEquals((moved + alone + elsewhere).toSet(), pending(desk).toSet(), "all three stretches as far")
    }

    @Test
    fun `a stroke copied is put down whole, as a stroke of its own`() {
        val desk = deskWithTheStroke()
        desk.selecting.select(left, aroundTheFirstStretch)
        desk.selecting.copy()
        assertEquals(stroke.toSet(), desk.state.value.clipboard.toSet())

        desk.selecting.paste(PageIndex(6), PagePoint(0.8f, 0.7f), onScreen = listOf(PageIndex(6), PageIndex(7)))

        val put = pending(desk).drop(5)
        assertEquals(listOf(6, 6, 7), put.map { it.page.value }, "each stretch as many pages further on as it was")
        val names = put.map { strokeOf(it).whole }.distinct()
        assertEquals(1, names.size, "the copy's stretches belong together")
        assertNotEquals("s1", names.single(), "and not to the stroke they were copied from")
        assertEquals(0.6f, strokeOf(put[0]).points.first().y, 0.001f, "moved down to the spot, the box's middle on it")
        assertEquals(1f, strokeOf(put[0]).points.last().x, 0.001f, "and still against the edge")
        assertEquals(put.take(2), picked(desk)?.drawn)
        assertEquals(put.drop(2), picked(desk)?.beside)

        desk.eraseAt(PageIndex(6), PagePoint(0.8f, 0.6f), pageAspect = 1f)
        assertEquals(stroke + alone + elsewhere, pending(desk), "rubbing out the copy leaves the original whole")
    }

    @Test
    fun `a stretch with no page on the screen to lie on is not put down`() {
        val desk = deskWithTheStroke()
        desk.selecting.select(left, aroundTheFirstStretch)
        desk.selecting.cut()
        assertEquals(listOf(alone, elsewhere), pending(desk), "cutting takes the whole stroke off")

        desk.selecting.paste(PageIndex(6), PagePoint(0.8f, 0.3f))

        assertEquals(listOf(6, 6), pending(desk).drop(2).map { it.page.value })
        assertEquals(emptyList<PageAnnotation>(), picked(desk)?.beside)
    }

    @Test
    fun `the style tool restyles the whole stroke at one touch, and one undo takes it back`() {
        val desk = deskWithTheStroke()
        desk.set(Pens(more = MoreTools(style = MoreTools().style.copy(color = red))))

        desk.touchUps.restyleAt(right, PagePoint(0.2f, 0.3f), pageAspect = 1f)

        val restyled = pending(desk).filter { strokeOf(it).whole == "s1" }
        assertEquals(3, restyled.size)
        assertTrue(restyled.all { strokeOf(it).color == red }, "the stretches on the other page as well")
        assertEquals(InkColor(-16777216), strokeOf(pending(desk).first { it == alone }).color)
        desk.undo()
        assertEquals((stroke + alone + elsewhere).toSet(), pending(desk).toSet())
    }

    @Test
    fun `a tape laid over two pages turns over on both at one touch`() {
        val desk = desk()
        val plain = Pens(more = MoreTools(tapePattern = null))
        val tape = listOf(
            PageAnnotation.Ink(left, plain.tape(listOf(PagePoint(0.6f, 0.5f), PagePoint(1f, 0.5f)))),
            PageAnnotation.Ink(right, plain.tape(listOf(PagePoint(0f, 0.5f), PagePoint(0.4f, 0.5f)))),
        ).asOneStroke("t1")
        tape.forEach(desk::drew)

        desk.touchUps.flipTapeAt(left, PagePoint(0.8f, 0.5f), pageAspect = 1f)
        assertEquals(listOf(false, false), pending(desk).map { strokeOf(it).covers })

        desk.undo()
        assertEquals(tape.toSet(), pending(desk).toSet(), "one undo covers both again")
    }
}
