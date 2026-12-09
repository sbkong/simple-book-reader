package com.irochi.simplebookreader.domain.annotation

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class EraserTest {
    private val black = InkColor(0xFF000000.toInt())
    private val page = PageIndex(2)

    private fun line(vararg points: Pair<Float, Float>, pressures: List<Float> = emptyList()) =
        Stroke(points.map { PagePoint(it.first, it.second) }, black, widthOfPage = 0.004f, PenKind.PEN, pressures)

    private fun cutting(x: Float, y: Float, reach: Float = 0.1f, aspect: Float = 1f) =
        Eraser(PagePoint(x, y), reach, aspect, cuts = true)

    private fun xs(stroke: Stroke) = stroke.points.map { it.x }

    private fun assertNear(expected: List<Float>, actual: List<Float>) {
        assertEquals(expected.size, actual.size, "$actual")
        expected.zip(actual).forEach { (want, got) -> assertEquals(want, got, NEAR, "$actual") }
    }

    @Test
    fun `an eraser crossing the middle of a line leaves the two ends, cut at the edge of its reach`() {
        val pieces = line(0.1f to 0.5f, 0.9f to 0.5f).cutBy(cutting(0.5f, 0.5f))

        assertEquals(2, pieces.size)
        assertNear(listOf(0.1f, 0.4f), xs(pieces[0]))
        assertNear(listOf(0.6f, 0.9f), xs(pieces[1]))
        assertTrue(pieces.all { it.color == black && it.widthOfPage == 0.004f && it.kind == PenKind.PEN })
    }

    @Test
    fun `an eraser at the end of a line shortens it`() {
        val shorter = line(0.1f to 0.5f, 0.5f to 0.5f, 0.9f to 0.5f).cutBy(cutting(0.9f, 0.5f)).single()

        assertNear(listOf(0.1f, 0.5f, 0.8f), xs(shorter))
    }

    @Test
    fun `an eraser at the start of a line shortens it from that side`() {
        val shorter = line(0.1f to 0.5f, 0.5f to 0.5f, 0.9f to 0.5f).cutBy(cutting(0.1f, 0.5f)).single()

        assertNear(listOf(0.2f, 0.5f, 0.9f), xs(shorter))
    }

    @Test
    fun `points under the eraser go and the cut falls between the points on either side`() {
        val bend = line(0.1f to 0.5f, 0.45f to 0.5f, 0.5f to 0.5f, 0.55f to 0.5f, 0.9f to 0.5f)

        val pieces = bend.cutBy(cutting(0.5f, 0.5f))

        assertNear(listOf(0.1f, 0.4f), xs(pieces[0]))
        assertNear(listOf(0.6f, 0.9f), xs(pieces[1]))
    }

    @Test
    fun `a line the eraser misses comes back whole`() {
        val whole = line(0.1f to 0.5f, 0.9f to 0.5f)

        assertEquals(listOf(whole), whole.cutBy(cutting(0.5f, 0.8f)))
        assertEquals(listOf(whole), whole.cutBy(cutting(0.5f, 0.6f)), "only touching the edge cuts nothing")
    }

    @Test
    fun `a line wholly under the eraser leaves nothing and neither does a scrap too short to be a line`() {
        assertEquals(emptyList<Stroke>(), line(0.48f to 0.5f, 0.52f to 0.5f).cutBy(cutting(0.5f, 0.5f)))
        assertEquals(emptyList<Stroke>(), line(0.5f to 0.5f).cutBy(cutting(0.5f, 0.5f)))
        assertEquals(1, line(0.5f to 0.5f).cutBy(cutting(0.9f, 0.9f)).size, "a dot the eraser misses stays")
    }

    @Test
    fun `how hard the pen pressed is kept along the pieces and worked out at each cut`() {
        val pressed = line(0.1f to 0.5f, 0.9f to 0.5f, pressures = listOf(0.2f, 1f))

        val pieces = pressed.cutBy(cutting(0.5f, 0.5f))

        assertNear(listOf(0.2f, 0.5f), pieces[0].pressures)
        assertNear(listOf(0.7f, 1f), pieces[1].pressures)
        assertTrue(line(0.1f to 0.5f, 0.9f to 0.5f).cutBy(cutting(0.5f, 0.5f)).all { it.pressures.isEmpty() })
    }

    @Test
    fun `the reach is a circle whatever the shape of the page`() {
        // On a page twice as tall as wide, a tenth of the width is a twentieth of the height.
        val down = line(0.5f to 0.1f, 0.5f to 0.9f)

        val pieces = down.cutBy(cutting(0.5f, 0.5f, aspect = 0.5f))

        assertEquals(listOf(0.1f, 0.45f), pieces[0].points.map { it.y }.map { Math.round(it * 100) / 100f })
        assertEquals(listOf(0.55f, 0.9f), pieces[1].points.map { it.y }.map { Math.round(it * 100) / 100f })
    }

    @Test
    fun `an eraser passing twice over one line leaves three pieces`() {
        val long = line(0.05f to 0.5f, 0.95f to 0.5f)

        val once = long.cutBy(cutting(0.3f, 0.5f, reach = 0.05f))
        val twice = once.flatMap { it.cutBy(cutting(0.7f, 0.5f, reach = 0.05f)) }

        assertEquals(3, twice.size)
        assertNear(listOf(0.35f, 0.65f), xs(twice[1]))
    }

    @Test
    fun `only a drawn line is cut and only by an eraser that cuts`() {
        val ink = PageAnnotation.Ink(page, line(0.1f to 0.5f, 0.9f to 0.5f))
        val note = PageAnnotation.Note(page, PagePoint(0.5f, 0.5f), "words")
        val whole = cutting(0.5f, 0.5f).copy(cuts = false)

        val left = ink.leftBy(cutting(0.5f, 0.5f))

        assertEquals(2, left.size)
        assertTrue(left.all { it is PageAnnotation.Ink && it.page == page })
        assertEquals(emptyList<PageAnnotation>(), ink.leftBy(whole), "without cutting the whole line goes")
        assertEquals(emptyList<PageAnnotation>(), note.leftBy(cutting(0.5f, 0.5f)), "a note goes as a whole")
    }

    private companion object {
        const val NEAR = 0.001f
    }
}
