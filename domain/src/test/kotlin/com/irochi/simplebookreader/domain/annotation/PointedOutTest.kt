package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** What a reader is shown who asks where something they drew is. */
class PointedOutTest {
    private val black = InkColor(-16777216)

    private fun stretch(page: Int, from: Float, to: Float, y: Float = 0.3f, width: Float = 0.004f) =
        PageAnnotation.Ink(
            PageIndex(page),
            Stroke(listOf(PagePoint(from, y), PagePoint(to, y)), black, width, PenKind.PEN),
        )

    private fun assertBox(expected: PageBox, actual: PageBox?) {
        requireNotNull(actual)
        assertEquals(expected.left, actual.left, 0.0001f, "left")
        assertEquals(expected.top, actual.top, 0.0001f, "top")
        assertEquals(expected.right, actual.right, 0.0001f, "right")
        assertEquals(expected.bottom, actual.bottom, 0.0001f, "bottom")
    }

    @Test
    fun `a stroke that runs over two pages is pointed out on both, the stretch asked for first`() {
        val across = listOf(stretch(0, 0.6f, 1f), stretch(1, 0f, 0.4f)).asOneStroke("s1")
        val alone = stretch(0, 0.2f, 0.4f, y = 0.8f)

        assertEquals(listOf(across[1], across[0]), across[1].pointedOutAmong(across + alone))
    }

    @Test
    fun `a line that is all of its stroke, or anything that is no line, is pointed out alone`() {
        val across = listOf(stretch(0, 0.6f, 1f), stretch(1, 0f, 0.4f)).asOneStroke("s1")
        val alone = stretch(0, 0.2f, 0.4f, y = 0.8f)
        val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.5f, 0.5f), "n")

        assertEquals(listOf(alone), alone.pointedOutAmong(across + alone + note))
        assertEquals(listOf(note), note.pointedOutAmong(across + alone + note))
    }

    @Test
    fun `a line is found in the box around it as thick as it is drawn`() {
        val line = stretch(0, 0.2f, 0.4f, y = 0.5f, width = 0.02f)

        assertBox(PageBox(0.19f, 0.495f, 0.41f, 0.505f), line.boxOnPage(pageAspect = 0.5f))
    }

    @Test
    fun `marked text is found in the box around all its words`() {
        val words = listOf(ContentBounds(0.2f, 0.1f, 0.9f, 0.12f), ContentBounds(0.1f, 0.12f, 0.5f, 0.14f))
        val marked = PageAnnotation.Highlight(PageIndex(0), words, black)

        assertBox(PageBox(0.1f, 0.1f, 0.9f, 0.14f), marked.boxOnPage(pageAspect = 0.7f))
        assertNull(PageAnnotation.Highlight(PageIndex(0), emptyList(), black).boxOnPage(pageAspect = 0.7f))
    }

    @Test
    fun `a note is found in the small sheet below and to the right of its pin`() {
        val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.5f, 0.25f), "n")

        assertBox(PageBox(0.5f, 0.25f, 0.54f, 0.27f), note.boxOnPage(pageAspect = 0.5f))
    }

    @Test
    fun `a note pinned by the edge of the page is found in a box that stays on the page`() {
        val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.98f, 0.99f), "n")

        assertBox(PageBox(0.98f, 0.99f, 1f, 1f), note.boxOnPage(pageAspect = 0.5f))
    }
}
