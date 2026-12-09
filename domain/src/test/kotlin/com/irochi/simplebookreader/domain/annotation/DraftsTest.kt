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
    fun `once saved nothing is pending and earlier steps can no longer be undone`() {
        val saved = Drafts.NONE.drew(first).drew(second).saved()

        assertEquals(Drafts.NONE, saved)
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
}
