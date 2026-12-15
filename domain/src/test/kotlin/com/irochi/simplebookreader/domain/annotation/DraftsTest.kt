package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DraftsTest {
    private val red = InkColor(0xFFFF0000.toInt())

    private fun line(page: Int, vararg points: Pair<Float, Float>) = PageAnnotation.Ink(
        PageIndex(page),
        Stroke(points.map { PagePoint(it.first, it.second) }, red, widthOfPage = 0.004f, PenKind.PEN),
    )

    private val first = line(0, 0.1f to 0.1f, 0.5f to 0.1f)
    private val second = line(0, 0.1f to 0.3f, 0.5f to 0.3f)

    @Test
    fun `a stroke needs a point and a point lies on the page`() {
        assertThrows(IllegalArgumentException::class.java) { Stroke(emptyList(), red, 0.004f, PenKind.PEN) }
        assertThrows(IllegalArgumentException::class.java) { PagePoint(1.2f, 0.5f) }
        assertThrows(IllegalArgumentException::class.java) { PagePoint(0.5f, -0.1f) }
        assertThrows(IllegalArgumentException::class.java) { Stroke(listOf(PagePoint(0f, 0f)), red, 0f, PenKind.PEN) }
    }

    @Test
    fun `what is drawn waits to be saved in the order it was drawn`() {
        val drafts = Drafts.NONE.drew(first).drew(second)

        assertEquals(listOf(first, second), drafts.pending)
        assertEquals(listOf(second), drafts.pendingOn(PageIndex(0)).takeLast(1))
        assertEquals(emptyList<PageAnnotation>(), drafts.pendingOn(PageIndex(1)))
    }

    @Test
    fun `undo takes back the last thing done and redo does it again`() {
        val drafts = Drafts.NONE.drew(first).drew(second)

        val undone = drafts.undo()
        assertEquals(listOf(first), undone.pending)
        assertEquals(listOf(first, second), undone.redo().pending)
        assertEquals(emptyList<PageAnnotation>(), undone.undo().pending)
    }

    @Test
    fun `changing one thing into another is a single step to undo and to redo`() {
        val changed = Drafts.NONE.drew(first).replaced(first, second)
        assertEquals(listOf(second), changed.pending)

        val undone = changed.undo()
        assertEquals(listOf(first), undone.pending, "one undo brings the old one back and takes the new one away")
        assertEquals(listOf(second), undone.redo().pending)
    }

    @Test
    fun `changing something already in the file leaves the new one waiting and undo draws the old one again`() {
        val changed = Drafts.NONE.replaced(first, second)
        assertEquals(listOf(second), changed.pending)

        assertEquals(listOf(first), changed.undo().pending)
    }

    @Test
    fun `one rub of the eraser takes a line away and leaves its pieces as one step`() {
        val pieces = listOf(line(0, 0.1f to 0.1f, 0.2f to 0.1f), line(0, 0.4f to 0.1f, 0.5f to 0.1f))

        val rubbed = Drafts.NONE.drew(first).drew(second).rubbed(first, pieces, joins = false)

        assertEquals(listOf(second) + pieces, rubbed.pending)
        assertEquals(listOf(second, first), rubbed.undo().pending)
        assertEquals(listOf(second) + pieces, rubbed.undo().redo().pending)
    }

    @Test
    fun `a whole pass of the eraser is undone at once however often it rubbed`() {
        val half = line(0, 0.1f to 0.1f, 0.3f to 0.1f)
        val quarter = line(0, 0.1f to 0.1f, 0.2f to 0.1f)
        val drawn = Drafts.NONE.drew(first).drew(second)

        val pass = drawn
            .rubbed(first, listOf(half), joins = false)
            .rubbed(half, listOf(quarter), joins = true)
            .rubbed(second, emptyList(), joins = true)

        assertEquals(listOf(quarter), pass.pending)
        assertEquals(setOf(first, second), pass.undo().pending.toSet(), "one undo and both lines are whole again")
        assertEquals(listOf(quarter), pass.undo().redo().pending)
    }

    @Test
    fun `a new pass of the eraser is a step of its own`() {
        val drawn = Drafts.NONE.drew(first).drew(second)

        val twoPasses = drawn.rubbed(first, emptyList(), joins = false).rubbed(second, emptyList(), joins = false)

        assertEquals(listOf(second), twoPasses.undo().pending, "only the second pass is taken back")
    }

    @Test
    fun `a rub cannot join a step that was not the eraser's`() {
        val rubbed = Drafts.NONE.drew(first).rubbed(first, emptyList(), joins = true)

        assertEquals(listOf(first), rubbed.undo().pending, "the drawing before it is not undone with it")
    }

    @Test
    fun `a line rubbed out of the file is drawn again by undo`() {
        val piece = line(0, 0.1f to 0.1f, 0.2f to 0.1f)

        val rubbed = Drafts.NONE.rubbed(first, listOf(piece), joins = false)

        assertEquals(listOf(piece), rubbed.pending)
        assertEquals(listOf(first), rubbed.undo().pending)
    }

    @Test
    fun `erasing can be undone`() {
        val drafts = Drafts.NONE.drew(first).drew(second).erased(first)
        assertEquals(listOf(second), drafts.pending)

        val restored = drafts.undo()

        assertEquals(setOf(first, second), restored.pending.toSet())
        assertEquals(listOf(second), restored.redo().pending)
    }

    @Test
    fun `erasing something already in the file can be undone by drawing it again`() {
        val saved = line(2, 0.2f to 0.2f, 0.4f to 0.4f)

        val drafts = Drafts.NONE.erased(saved)
        assertEquals(emptyList<PageAnnotation>(), drafts.pending)

        assertEquals(listOf(saved), drafts.undo().pending)
    }

    @Test
    fun `there is nothing to undo at the start and nothing to redo after doing something new`() {
        assertFalse(Drafts.NONE.canUndo)
        assertFalse(Drafts.NONE.canRedo)
        assertEquals(Drafts.NONE, Drafts.NONE.undo())
        assertEquals(Drafts.NONE, Drafts.NONE.redo())

        val redrawn = Drafts.NONE.drew(first).undo().drew(second)
        assertTrue(redrawn.canUndo)
        assertFalse(redrawn.canRedo)
        assertEquals(listOf(second), redrawn.redo().pending)
    }

    @Test
    fun `the eraser hits a stroke it passes within reach of`() {
        // A square page, a horizontal line at a tenth of the way down.
        assertTrue(first.stroke.isHitBy(PagePoint(0.3f, 0.11f), reach = 0.02f, pageAspect = 1f))
        assertFalse(first.stroke.isHitBy(PagePoint(0.3f, 0.2f), reach = 0.02f, pageAspect = 1f))
        assertTrue(first.stroke.isHitBy(PagePoint(0.51f, 0.1f), reach = 0.02f, pageAspect = 1f), "just past the end")
        assertFalse(first.stroke.isHitBy(PagePoint(0.7f, 0.1f), reach = 0.02f, pageAspect = 1f), "far past the end")
    }

    @Test
    fun `reach is measured across the page so a tall page does not stretch it`() {
        // On a page twice as tall as wide, 0.02 of the height is 0.04 of the width.
        val tall = 0.5f
        assertFalse(first.stroke.isHitBy(PagePoint(0.3f, 0.12f), reach = 0.03f, pageAspect = tall))
        assertTrue(first.stroke.isHitBy(PagePoint(0.3f, 0.12f), reach = 0.05f, pageAspect = tall))
    }

    @Test
    fun `distance to a slanted stroke is measured straight across to it`() {
        val slanted = line(0, 0.1f to 0.1f, 0.5f to 0.5f).stroke

        assertTrue(slanted.isHitBy(PagePoint(0.3f, 0.3f), reach = 0.001f, pageAspect = 1f), "on the line")
        // (0.4, 0.2) is 0.2 / sqrt(2) = 0.141 away from the line.
        assertFalse(slanted.isHitBy(PagePoint(0.4f, 0.2f), reach = 0.13f, pageAspect = 1f))
        assertTrue(slanted.isHitBy(PagePoint(0.4f, 0.2f), reach = 0.15f, pageAspect = 1f))
        // Beyond the far end the distance is to the end point: (0.7, 0.5) is 0.2 from (0.5, 0.5).
        assertFalse(slanted.isHitBy(PagePoint(0.7f, 0.5f), reach = 0.19f, pageAspect = 1f))
        assertTrue(slanted.isHitBy(PagePoint(0.7f, 0.5f), reach = 0.21f, pageAspect = 1f))
        // Before the near end the distance is to the start: (0.1, 0.0) is 0.1 from (0.1, 0.1).
        assertFalse(slanted.isHitBy(PagePoint(0.1f, 0.0f), reach = 0.09f, pageAspect = 1f))
        assertTrue(slanted.isHitBy(PagePoint(0.1f, 0.0f), reach = 0.11f, pageAspect = 1f))
    }

    @Test
    fun `the eraser hits a highlight it touches and a note it is close to`() {
        val highlight = PageAnnotation.Highlight(
            PageIndex(0),
            listOf(ContentBounds(0.1f, 0.1f, 0.5f, 0.13f), ContentBounds(0.1f, 0.13f, 0.3f, 0.16f)),
            red,
        )
        val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.8f, 0.2f), "note")

        assertTrue(highlight.isHitBy(PagePoint(0.2f, 0.15f), reach = 0.01f, pageAspect = 1f), "inside the second box")
        assertTrue(highlight.isHitBy(PagePoint(0.505f, 0.12f), reach = 0.01f, pageAspect = 1f), "within reach")
        assertFalse(highlight.isHitBy(PagePoint(0.45f, 0.15f), reach = 0.01f, pageAspect = 1f), "beside the short box")
        assertTrue(note.isHitBy(PagePoint(0.82f, 0.21f), reach = 0.01f, pageAspect = 1f), "on the note's sheet")
        assertFalse(note.isHitBy(PagePoint(0.6f, 0.2f), reach = 0.01f, pageAspect = 1f))
        assertTrue(first.isHitBy(PagePoint(0.3f, 0.11f), reach = 0.02f, pageAspect = 1f), "a pen line as before")
    }

    @Test
    fun `what waited to be saved when the book was last open is waiting again with nothing to undo`() {
        val restored = Drafts.waiting(listOf(first, second))

        assertEquals(listOf(first, second), restored.pending)
        assertFalse(restored.canUndo)
    }

    @Test
    fun `a dot is hit when the eraser is close to it`() {
        val dot = line(0, 0.5f to 0.5f).stroke

        assertTrue(dot.isHitBy(PagePoint(0.51f, 0.5f), reach = 0.02f, pageAspect = 1f))
        assertFalse(dot.isHitBy(PagePoint(0.6f, 0.5f), reach = 0.02f, pageAspect = 1f))
    }

    @Test
    fun `several annotations changed at once are one step to undo and to redo`() {
        val drafts = Drafts.NONE.drew(first).drew(second)
        val movedFirst = first.copy(page = PageIndex(5))
        val movedSecond = second.copy(page = PageIndex(5))

        val changed = drafts.changed(gone = listOf(first, second), added = listOf(movedFirst, movedSecond))

        assertEquals(listOf(movedFirst, movedSecond), changed.pending)
        assertEquals(listOf(first, second), changed.undo().pending.sortedBy { it == second })
        assertEquals(changed.pending, changed.undo().redo().pending)
    }

    @Test
    fun `changing one that is not the reader's own adds the new one and undo brings the old one in`() {
        val inFile = first
        val recoloured = first.copy(page = PageIndex(7))

        val changed = Drafts.NONE.changed(gone = listOf(inFile), added = listOf(recoloured))

        assertEquals(listOf(recoloured), changed.pending)
        assertEquals(listOf(inFile), changed.undo().pending)
    }

    private fun thick(line: PageAnnotation.Ink) = line.copy(stroke = line.stroke.copy(widthOfPage = 0.02f))

    @Test
    fun `lines given their final look after they were drawn are still the one step that drew them`() {
        val drawn = Drafts.NONE.drew(first)
        val fitted = drawn.settled(listOf(first), listOf(thick(first)))
        assertEquals(listOf(thick(first)), fitted.pending)
        assertEquals(emptyList<PageAnnotation>(), fitted.undo().pending, "one undo takes it back")
        assertEquals(listOf(thick(first)), fitted.undo().redo().pending, "and redo brings it back as it was made")

        val together = Drafts.NONE.changed(emptyList(), listOf(first, second))
        val both = together.settled(listOf(first, second), listOf(thick(first), thick(second)))
        assertEquals(listOf(thick(first), thick(second)), both.pending)
        assertEquals(emptyList<PageAnnotation>(), both.undo().pending)
    }

    @Test
    fun `a line taken back before its final look came stays taken back`() {
        val undone = Drafts.NONE.drew(first).undo()
        assertEquals(undone, undone.settled(listOf(first), listOf(thick(first))))
        val drawn = Drafts.NONE.drew(first)
        assertEquals(drawn, drawn.settled(listOf(first), emptyList()), "as many are made as were drawn")
        val later = Drafts.NONE.drew(first).drew(second).settled(listOf(first), listOf(thick(first)))
        assertEquals(listOf(thick(first), second), later.pending, "what was drawn after it keeps its place")
        assertEquals(listOf(thick(first)), later.undo().pending)
    }
}
