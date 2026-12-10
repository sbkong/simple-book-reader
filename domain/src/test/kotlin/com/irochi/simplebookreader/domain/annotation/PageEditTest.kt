package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ContentBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PageEditTest {
    private val five = PageCount(5)
    private val black = InkColor(0xFF000000.toInt())

    private fun page(index: Int) = PageIndex(index)

    private fun places(edit: PageEdit) = (0 until 5).map { edit.placeOf(page(it))?.value }

    @Test
    fun `a blank page put in before a page moves that page and those after it back`() {
        val edit = PageEdit.AddBlank(page(2), after = false)

        assertEquals(page(2), edit.at)
        assertEquals(listOf(0, 1, 3, 4, 5), places(edit))
        assertEquals(PageCount(6), edit.countAfter(five))
        assertEquals(page(2), edit.shownAfter(five))
    }

    @Test
    fun `a blank page put in behind a page leaves that page where it is`() {
        val edit = PageEdit.AddBlank(page(2), after = true)

        assertEquals(page(3), edit.at)
        assertEquals(listOf(0, 1, 2, 4, 5), places(edit))
        assertEquals(page(3), edit.shownAfter(five))
        assertEquals(page(5), PageEdit.AddBlank(page(4), after = true).shownAfter(five), "also behind the last page")
    }

    @Test
    fun `a page taken out is gone and those after it move up`() {
        val edit = PageEdit.Remove(page(2))

        assertEquals(listOf(0, 1, null, 2, 3), places(edit))
        assertEquals(PageCount(4), edit.countAfter(five))
        assertEquals(page(2), edit.shownAfter(five), "the page that took its place")
        assertEquals(page(3), PageEdit.Remove(page(4)).shownAfter(five), "or the new last page")
    }

    @Test
    fun `a turned page stays where it is`() {
        val edit = PageEdit.Rotate(page(2), clockwise = true)

        assertEquals(listOf(0, 1, 2, 3, 4), places(edit))
        assertEquals(five, edit.countAfter(five))
        assertEquals(page(2), edit.shownAfter(five))
    }

    @Test
    fun `a change fits a book that has the page and keeps at least one`() {
        assertTrue(PageEdit.Remove(page(4)).fits(five))
        assertFalse(PageEdit.Remove(page(5)).fits(five))
        assertFalse(PageEdit.Remove(page(0)).fits(PageCount(1)), "the only page stays")
        assertTrue(PageEdit.Rotate(page(0), clockwise = false).fits(PageCount(1)))
        assertTrue(PageEdit.AddBlank(page(0), after = true).fits(PageCount(1)))
        assertFalse(PageEdit.AddBlank(page(1), after = false).fits(PageCount(1)))
    }

    @Test
    fun `the cover changes only with the first page`() {
        assertTrue(PageEdit.AddBlank(page(0), after = false).changesTheFront)
        assertFalse(PageEdit.AddBlank(page(0), after = true).changesTheFront)
        assertTrue(PageEdit.Remove(page(0)).changesTheFront)
        assertFalse(PageEdit.Remove(page(1)).changesTheFront)
        assertTrue(PageEdit.Rotate(page(0), clockwise = true).changesTheFront)
        assertFalse(PageEdit.Rotate(page(3), clockwise = true).changesTheFront)
    }

    private val across = listOf(PagePoint(0.1f, 0.2f), PagePoint(0.5f, 0.2f))
    private val line = PageAnnotation.Ink(page(2), Stroke(across, black, 0.01f, PenKind.PEN))
    private val note = PageAnnotation.Note(page(3), PagePoint(0.25f, 0.75f), "remember")

    @Test
    fun `what was drawn goes with its page or is gone with it`() {
        assertEquals(page(3), line.after(PageEdit.AddBlank(page(1), after = false), SHAPE)?.page)
        assertEquals(line, line.after(PageEdit.AddBlank(page(2), after = true), SHAPE))
        assertNull(line.after(PageEdit.Remove(page(2)), SHAPE))
        assertEquals(note.copy(page = page(2)), note.after(PageEdit.Remove(page(2)), SHAPE))
        assertEquals(note, note.after(PageEdit.Rotate(page(2), clockwise = true), SHAPE), "another page was turned")
    }

    private fun assertPoint(x: Float, y: Float, actual: PagePoint) {
        assertEquals(x, actual.x, 0.0001f, "x")
        assertEquals(y, actual.y, 0.0001f, "y")
    }

    @Test
    fun `a line turns with its page and keeps its thickness on the paper`() {
        val turned = line.after(PageEdit.Rotate(page(2), clockwise = true), SHAPE) as PageAnnotation.Ink

        assertEquals(page(2), turned.page)
        assertPoint(0.8f, 0.1f, turned.stroke.points[0])
        assertPoint(0.8f, 0.5f, turned.stroke.points[1])
        assertEquals(0.005f, turned.stroke.widthOfPage, 0.00001f, "the page is now twice as wide as it was")

        val back = line.after(PageEdit.Rotate(page(2), clockwise = false), SHAPE) as PageAnnotation.Ink
        assertPoint(0.2f, 0.9f, back.stroke.points[0])
        assertPoint(0.2f, 0.5f, back.stroke.points[1])
    }

    @Test
    fun `a note's pin and marked words turn with their page`() {
        val pinned = note.after(PageEdit.Rotate(page(3), clockwise = true), SHAPE) as PageAnnotation.Note
        assertPoint(0.25f, 0.25f, pinned.at)

        val marked = PageAnnotation.Highlight(page(1), listOf(ContentBounds(0.1f, 0.2f, 0.6f, 0.3f)), black)
        val turned = marked.after(PageEdit.Rotate(page(1), clockwise = true), SHAPE) as PageAnnotation.Highlight
        val box = turned.boxes.single()
        assertEquals(0.7f, box.left, 0.0001f)
        assertEquals(0.1f, box.top, 0.0001f)
        assertEquals(0.8f, box.right, 0.0001f)
        assertEquals(0.6f, box.bottom, 0.0001f)

        val other = marked.after(PageEdit.Rotate(page(1), clockwise = false), SHAPE) as PageAnnotation.Highlight
        assertEquals(0.2f, other.boxes.single().left, 0.0001f)
        assertEquals(0.4f, other.boxes.single().top, 0.0001f)
    }

    @Test
    fun `turning a page four times brings everything on it back`() {
        var turned: PageAnnotation = line
        var shape = SHAPE
        repeat(4) {
            turned = checkNotNull(turned.after(PageEdit.Rotate(page(2), clockwise = true), shape))
            shape = 1f / shape
        }

        val stroke = (turned as PageAnnotation.Ink).stroke
        assertPoint(0.1f, 0.2f, stroke.points[0])
        assertPoint(0.5f, 0.2f, stroke.points[1])
        assertEquals(0.01f, stroke.widthOfPage, 0.00001f)
    }

    @Test
    fun `a mark on one of the file's own annotations goes with its page`() {
        val mark = FileMark(page(2), index = 4)

        assertEquals(FileMark(page(3), 4), mark.after(PageEdit.AddBlank(page(0), after = false)))
        assertEquals(FileMark(page(1), 4), mark.after(PageEdit.Remove(page(0))))
        assertNull(mark.after(PageEdit.Remove(page(2))))
        assertEquals(mark, mark.after(PageEdit.Rotate(page(2), clockwise = true)))
    }

    private companion object {
        /** A page twice as tall as wide. */
        const val SHAPE = 2f
    }
}
