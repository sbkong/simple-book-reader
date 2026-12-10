package com.irochi.simplebookreader.domain.annotation

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ShapesTest {
    /** A hand is never exact: every point is a little off, the same way each time the test runs. */
    private fun shaky(x: Float, y: Float, k: Int, by: Float = 0.004f) =
        PagePoint(x + by * sin(k * 1.7f), y + by * cos(k * 2.3f))

    private fun along(from: PagePoint, to: PagePoint, steps: Int = 12, by: Float = 0.004f): List<PagePoint> =
        (0..steps).map { k -> shaky(from.x + (to.x - from.x) * k / steps, from.y + (to.y - from.y) * k / steps, k, by) }

    private fun through(vararg corners: PagePoint): List<PagePoint> =
        corners.toList().zipWithNext().flatMap { (from, to) -> along(from, to).dropLast(1) } + corners.last()

    private fun round(cx: Float, cy: Float, wide: Float, tall: Float, steps: Int = 40): List<PagePoint> =
        (0..steps).map { k ->
            val turn = 2 * PI * k / steps
            shaky(cx + wide * cos(turn).toFloat(), cy + tall * sin(turn).toFloat(), k)
        }

    private fun p(x: Float, y: Float) = PagePoint(x, y)

    private fun widthOf(shape: List<PagePoint>) = shape.maxOf { it.x } - shape.minOf { it.x }

    private fun heightOf(shape: List<PagePoint>) = shape.maxOf { it.y } - shape.minOf { it.y }

    @Test
    fun `a line drawn nearly straight becomes the straight line between its ends`() {
        val drawn = along(p(0.1f, 0.2f), p(0.8f, 0.5f))

        assertEquals(listOf(drawn.first(), drawn.last()), straightLine(drawn, 1f))
        assertEquals(listOf(drawn.first(), drawn.last()), neatShape(drawn, 1f))
    }

    @Test
    fun `a line that bends or doubles back is not straight`() {
        val bent = through(p(0.1f, 0.2f), p(0.5f, 0.35f), p(0.8f, 0.2f))
        val doubled = through(p(0.1f, 0.2f), p(0.8f, 0.2f), p(0.45f, 0.2f))

        assertNull(straightLine(bent, 1f))
        assertNull(straightLine(doubled, 1f), "it is much longer than the way between its ends")
        assertNull(straightLine(listOf(p(0.3f, 0.3f), p(0.3f, 0.3f)), 1f), "a dot is not a line")
    }

    @Test
    fun `how straight a line is is judged on the page as it is seen`() {
        // On a page three times as tall as wide, a sag of 0.02 of the height is 0.06 of the width.
        val sagging = (0..10).map { k -> p(0.2f + 0.05f * k, 0.5f + 0.02f * sin(PI * k / 10).toFloat()) }

        assertNotNull(straightLine(sagging, 3f), "on a wide page it hardly sags")
        assertNull(straightLine(sagging, 1f / 3f), "on a tall page it sags a good deal")
    }

    @Test
    fun `a circle drawn by hand becomes a true circle where it was drawn`() {
        val neat = checkNotNull(neatShape(round(0.5f, 0.5f, 0.2f, 0.21f), 1f))

        val radii = neat.map { hypot(it.x - 0.5f, it.y - 0.5f) }
        assertTrue(radii.all { abs(it - radii.first()) < 0.002f }, "every point is as far from the middle: $radii")
        assertEquals(0.205f, radii.first(), 0.01f)
        assertEquals(neat.first().x, neat.last().x, 0.0001f)
        assertEquals(neat.first().y, neat.last().y, 0.0001f)
        assertTrue(neat.size > 40, "round enough to look round")
    }

    @Test
    fun `an oval stays an oval`() {
        val neat = checkNotNull(neatShape(round(0.5f, 0.4f, 0.3f, 0.1f), 1f))

        assertEquals(0.6f, widthOf(neat), 0.02f)
        assertEquals(0.2f, heightOf(neat), 0.02f)
    }

    @Test
    fun `a circle is a circle as seen on the page whatever the page's shape`() {
        // Half as wide as tall: a circle seen on it spans twice as much of the width as of the height.
        val seenRound = round(0.5f, 0.5f, 0.3f, 0.15f)

        val neat = checkNotNull(neatShape(seenRound, 0.5f))

        assertEquals(widthOf(neat), heightOf(neat) * 2, 0.01f)
    }

    @Test
    fun `a box drawn nearly upright becomes an upright rectangle`() {
        val drawn = through(p(0.2f, 0.2f), p(0.7f, 0.21f), p(0.71f, 0.5f), p(0.19f, 0.49f), p(0.2f, 0.21f))

        val neat = checkNotNull(neatShape(drawn, 1f))

        assertEquals(5, neat.size, "four corners, and back to the first")
        assertEquals(neat.first(), neat.last())
        assertEquals(2, neat.map { it.x }.distinct().size, "its sides stand straight: $neat")
        assertEquals(2, neat.map { it.y }.distinct().size)
        assertEquals(0.52f, widthOf(neat), 0.03f)
    }

    @Test
    fun `where the pen began along a side is not taken for a corner`() {
        val drawn = through(p(0.4f, 0.2f), p(0.7f, 0.2f), p(0.7f, 0.5f), p(0.2f, 0.5f), p(0.2f, 0.2f), p(0.39f, 0.2f))

        assertEquals(5, checkNotNull(neatShape(drawn, 1f)).size)
    }

    @Test
    fun `a triangle keeps its three corners`() {
        val drawn = through(p(0.5f, 0.2f), p(0.8f, 0.7f), p(0.2f, 0.7f), p(0.5f, 0.21f))

        val neat = checkNotNull(neatShape(drawn, 1f))

        assertEquals(4, neat.size)
        assertEquals(neat.first(), neat.last())
        assertTrue(neat.any { abs(it.x - 0.8f) < 0.03f && abs(it.y - 0.7f) < 0.03f }, "$neat")
        assertTrue(neat.any { abs(it.x - 0.2f) < 0.03f && abs(it.y - 0.7f) < 0.03f }, "$neat")
    }

    @Test
    fun `a four-sided shape drawn on the slant keeps its slant`() {
        val drawn = through(p(0.5f, 0.2f), p(0.8f, 0.5f), p(0.5f, 0.8f), p(0.2f, 0.5f), p(0.5f, 0.21f))

        val neat = checkNotNull(neatShape(drawn, 1f))

        assertEquals(5, neat.size)
        assertTrue(neat.map { it.x }.distinct().size > 2, "a diamond, not an upright box: $neat")
    }

    @Test
    fun `handwriting and open curves are left as they were drawn`() {
        val wave = (0..40).map { k -> p(0.1f + 0.02f * k, 0.5f + 0.1f * sin(k * 0.8f)) }
        val arc = round(0.5f, 0.5f, 0.2f, 0.2f).take(24)
        val star = through(
            p(0.5f, 0.1f), p(0.6f, 0.9f), p(0.1f, 0.4f), p(0.9f, 0.4f), p(0.4f, 0.9f), p(0.5f, 0.11f),
        )

        assertNull(neatShape(wave, 1f))
        assertNull(neatShape(arc, 1f), "it does not end where it began")
        assertNull(neatShape(star, 1f), "five corners are none of the shapes known")
        assertNull(neatShape(listOf(p(0.5f, 0.5f), p(0.5f, 0.5f), p(0.5f, 0.5f)), 1f), "a dot")
    }

    @Test
    fun `a shape drawn against the page's edge stays on the page`() {
        val drawn = (0..40).map { k ->
            val turn = 2 * PI * k / 40
            p((0.1f + 0.1f * cos(turn).toFloat()).coerceIn(0f, 1f), 0.5f + 0.115f * sin(turn).toFloat())
        }

        val neat = checkNotNull(neatShape(drawn, 1f))

        assertTrue(neat.all { it.x in 0f..1f && it.y in 0f..1f })
    }
}
