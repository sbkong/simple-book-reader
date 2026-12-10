package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SelectingTest {
    private val page = PageIndex(0)
    private fun p(x: Float, y: Float) = PagePoint(x, y)

    private fun line(vararg points: PagePoint) =
        PageAnnotation.Ink(page, Stroke(points.toList(), InkColor(-16777216), 0.004f, PenKind.PEN))

    private val square = Loop(listOf(p(0.2f, 0.2f), p(0.6f, 0.2f), p(0.6f, 0.6f), p(0.2f, 0.6f)))

    @Test
    fun `a loop holds what is inside it and nothing outside`() {
        assertTrue(square.holds(p(0.4f, 0.4f)))
        assertTrue(square.holds(p(0.21f, 0.59f)))
        assertFalse(square.holds(p(0.1f, 0.4f)), "left of it")
        assertFalse(square.holds(p(0.7f, 0.4f)), "right of it")
        assertFalse(square.holds(p(0.4f, 0.1f)), "above it")
        assertFalse(square.holds(p(0.4f, 0.7f)), "below it")
    }

    @Test
    fun `a loop with a dent does not hold what lies in the dent`() {
        val dented = Loop(listOf(p(0.1f, 0.1f), p(0.9f, 0.1f), p(0.9f, 0.9f), p(0.5f, 0.3f), p(0.1f, 0.9f)))

        assertTrue(dented.holds(p(0.2f, 0.5f)))
        assertTrue(dented.holds(p(0.8f, 0.5f)))
        assertFalse(dented.holds(p(0.5f, 0.8f)), "inside the box around the loop, yet outside the loop")
    }

    @Test
    fun `a line wholly inside is picked and one wholly outside is not`() {
        assertTrue(square.picks(line(p(0.3f, 0.3f), p(0.5f, 0.5f)), partly = false))
        assertFalse(square.picks(line(p(0.7f, 0.7f), p(0.9f, 0.9f)), partly = true))
    }

    @Test
    fun `a line partly inside is picked only when the reader wants those too`() {
        val crossing = line(p(0.3f, 0.3f), p(0.9f, 0.3f))

        assertTrue(square.picks(crossing, partly = true))
        assertFalse(square.picks(crossing, partly = false))
    }

    @Test
    fun `only lines are picked`() {
        val note = PageAnnotation.Note(page, p(0.4f, 0.4f), "inside")
        val words = listOf(ContentBounds(0.3f, 0.3f, 0.5f, 0.35f))
        val marked = PageAnnotation.Highlight(page, words, InkColor(0x59FFEB3B))

        assertFalse(square.picks(note, partly = true))
        assertFalse(square.picks(marked, partly = true))
    }

    @Test
    fun `a rectangle is dragged out from any corner to the opposite one`() {
        val dragged = Loop.box(p(0.6f, 0.6f), p(0.2f, 0.2f))

        assertTrue(dragged.holds(p(0.4f, 0.4f)))
        assertTrue(dragged.holds(p(0.25f, 0.55f)))
        assertFalse(dragged.holds(p(0.7f, 0.4f)))
        assertFalse(dragged.holds(p(0.4f, 0.65f)))
    }
}
