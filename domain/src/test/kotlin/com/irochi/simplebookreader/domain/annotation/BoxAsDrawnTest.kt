package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The box around what is picked holds the lines as thick as they are drawn. */
class BoxAsDrawnTest {
    private val page = PageIndex(0)

    private fun line(width: Float, vararg points: PagePoint) =
        PageAnnotation.Ink(page, Stroke(points.toList(), InkColor(-16777216), width, PenKind.PEN))

    private fun assertBox(left: Float, top: Float, right: Float, bottom: Float, box: PageBox?) {
        val found = box ?: error("no box")
        assertEquals(left, found.left, NEAR, "left")
        assertEquals(top, found.top, NEAR, "top")
        assertEquals(right, found.right, NEAR, "right")
        assertEquals(bottom, found.bottom, NEAR, "bottom")
    }

    @Test
    fun `a broad level line has a box as tall as the line is thick`() {
        val tape = line(0.1f, PagePoint(0.2f, 0.5f), PagePoint(0.6f, 0.5f))

        assertBox(0.15f, 0.45f, 0.65f, 0.55f, boxAsDrawn(listOf(tape), pageAspect = 1f))
    }

    @Test
    fun `on a page taller than wide the thickness is a smaller share of the height`() {
        val tape = line(0.1f, PagePoint(0.2f, 0.5f), PagePoint(0.6f, 0.5f))

        assertBox(0.15f, 0.475f, 0.65f, 0.525f, boxAsDrawn(listOf(tape), pageAspect = 0.5f))
    }

    @Test
    fun `the box goes round every line, each by its own thickness`() {
        val thin = line(0.02f, PagePoint(0.1f, 0.2f), PagePoint(0.3f, 0.3f))
        val broad = line(0.1f, PagePoint(0.5f, 0.6f), PagePoint(0.7f, 0.8f))

        assertBox(0.09f, 0.19f, 0.75f, 0.85f, boxAsDrawn(listOf(thin, broad), pageAspect = 1f))
        assertBox(0.09f, 0.19f, 0.75f, 0.85f, boxAsDrawn(listOf(broad, thin), pageAspect = 1f))
    }

    @Test
    fun `the box does not leave the page`() {
        val atTheCorner = line(0.1f, PagePoint(0.01f, 0.02f), PagePoint(0.99f, 0.98f))

        assertBox(0f, 0f, 1f, 1f, boxAsDrawn(listOf(atTheCorner), pageAspect = 1f))
    }

    @Test
    fun `several lines close to the page's edges have a box that stops at the edges`() {
        val byTheLeft = line(0.03f, PagePoint(0.01f, 0.25f), PagePoint(0.3f, 0.3f))
        val byTheTop = line(0.03f, PagePoint(0.5f, 0.005f), PagePoint(0.6f, 0.2f))
        val byTheCorner = line(0.03f, PagePoint(0.8f, 0.9f), PagePoint(0.995f, 0.995f))

        assertBox(0f, 0f, 1f, 1f, boxAsDrawn(listOf(byTheLeft, byTheTop, byTheCorner), pageAspect = 1f))
        assertBox(0f, 0f, 0.615f, 0.315f, boxAsDrawn(listOf(byTheTop, byTheLeft), pageAspect = 1f))
    }

    @Test
    fun `what is not a line has no box`() {
        val note = PageAnnotation.Note(page, PagePoint(0.5f, 0.5f), "a note")

        assertNull(boxAsDrawn(listOf(note), pageAspect = 1f))
        assertNull(boxAsDrawn(emptyList(), pageAspect = 1f))
    }

    private companion object {
        const val NEAR = 0.0001f
    }
}
