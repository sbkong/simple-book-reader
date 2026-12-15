package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

/** One stroke is one thing, on however many pages it lies: what is done to a stretch is done to all. */
class WholeStrokesTest {
    private val black = InkColor(-16777216)
    private val red = InkColor(0xFFD32F2F.toInt())

    private fun stretch(page: Int, from: Float, to: Float, y: Float = 0.3f) = PageAnnotation.Ink(
        PageIndex(page),
        Stroke(listOf(PagePoint(from, y), PagePoint(to, y)), black, 0.004f, PenKind.PEN),
    )

    private fun nameOf(line: PageAnnotation) = (line as? PageAnnotation.Ink)?.stroke?.whole

    private val across = listOf(stretch(0, 0.6f, 1f), stretch(1, 0f, 0.4f)).asOneStroke("s1")
    private val alone = stretch(0, 0.2f, 0.4f, y = 0.8f)
    private val note = PageAnnotation.Note(PageIndex(0), PagePoint(0.5f, 0.5f), "n")

    @Test
    fun `the other stretches of several lines are each found once and none of the lines themselves`() {
        val back = stretch(0, 0.9f, 1f, y = 0.5f).let { listOf(it).asOneStroke("s1").single() }
        val all = across + back + alone + note

        assertEquals(listOf(across[1], back), listOf(across[0], alone).otherStretchesAmong(all))
        assertEquals(listOf(back), across.otherStretchesAmong(all), "those already among the lines are not other")
        assertEquals(emptyList<PageAnnotation>(), listOf(alone, note).otherStretchesAmong(all))
    }

    @Test
    fun `copies are strokes of their own whose stretches still belong together`() {
        val second = listOf(stretch(2, 0.5f, 1f), stretch(3, 0f, 0.5f)).asOneStroke("s2")
        var given = 0

        val copies = (across + second + alone + note).asStrokesOfTheirOwn { "new${given++}" }

        assertEquals(listOf("new0", "new0", "new1", "new1", null, null), copies.map(::nameOf))
        assertNotEquals(nameOf(across[0]), nameOf(copies[0]), "so rubbing out the copy leaves the original")
        assertEquals(alone, copies[4])
        assertEquals(note, copies[5])
    }

    @Test
    fun `a stroke over the edge between two pages moves along the edge and not across it`() {
        val boxes = boxesByPage(across + alone)

        assertEquals(2, boxes.size, "one box for each page")
        assertShift(0f, 0.1f, shiftWithinAll(boxes, 0.3f, 0.1f), "it lies against the edge on both pages")
        assertShift(0f, -0.3f, shiftWithinAll(boxes, -0.3f, -0.9f), "and stays on the page upwards")
        assertShift(0.3f, 0.1f, shiftWithinAll(boxesByPage(listOf(alone)), 0.3f, 0.1f), "a line on one page")
        assertShift(0.3f, 0.1f, shiftWithinAll(boxesByPage(listOf(note)), 0.3f, 0.1f), "nothing holds it")
    }

    private fun assertShift(dx: Float, dy: Float, shift: Shift, why: String) {
        assertEquals(dx, shift.dx, 0.0001f, why)
        assertEquals(dy, shift.dy, 0.0001f, why)
    }

    @Test
    fun `restyling one stretch restyles the whole stroke in one step`() {
        val drafts = (across + alone).fold(Drafts.NONE) { drafts, line -> drafts.drew(line) }
        fun inRed(line: PageAnnotation) = line.recoloured(red)

        val restyled = drafts.restyledBy(across[0], joins = false, ::inRed)

        assertEquals(listOf(alone) + across.map(::inRed), restyled.pending)
        assertEquals(drafts.pending.toSet(), restyled.undo().pending.toSet(), "one undo brings both stretches back")
        val next = restyled.restyledBy(alone, joins = true, ::inRed)
        assertEquals(drafts.pending.toSet(), next.undo().pending.toSet(), "a pass that goes on is still one step")
        val apart = restyled.restyledBy(alone, joins = false, ::inRed)
        assertEquals(restyled.pending.toSet(), apart.undo().pending.toSet(), "a new pass is a step of its own")
        assertEquals(listOf<PageAnnotation>(alone), drafts.restyledBy(across[0], joins = false) { null }.pending)
    }

    @Test
    fun `what is put down keeps each stretch as many pages further on as it was`() {
        val copied = across + alone

        val put = copied.putDownOn(PageIndex(4), origin = PageIndex(0)) { it == 5 }
        assertEquals(listOf(4, 5, 4), put.map { it.page.value })

        val alonePage = copied.putDownOn(PageIndex(4), origin = PageIndex(0)) { false }
        assertEquals(listOf(4, 4), alonePage.map { it.page.value }, "a stretch with no page to lie on is left out")

        val before = across.reversed().putDownOn(PageIndex(0), origin = PageIndex(1)) { true }
        assertEquals(listOf(0), before.map { it.page.value }, "there is no page before the first")
        assertEquals(PageIndex(2), note.on(PageIndex(2)).page)
        assertEquals(PageIndex(2), PageAnnotation.Highlight(PageIndex(0), emptyList(), black).on(PageIndex(2)).page)
    }
}
