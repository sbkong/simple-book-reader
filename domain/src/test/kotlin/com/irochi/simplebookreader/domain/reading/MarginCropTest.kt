package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MarginCropTest {
    // Body text of a real book: even pages sit to the right, odd pages to the left.
    private val evenBody = ContentBounds(0.19f, 0.08f, 0.89f, 0.95f)
    private val oddBody = ContentBounds(0.11f, 0.08f, 0.81f, 0.95f)
    private val chapterOpener = ContentBounds(0.19f, 0.03f, 0.96f, 0.95f)

    private fun bookOf(pages: Int, special: Map<Int, ContentBounds?> = emptyMap()): Map<PageIndex, ContentBounds?> =
        (0 until pages).associate { index ->
            PageIndex(index) to if (index in special) special[index] else if (index % 2 == 0) evenBody else oddBody
        }

    private fun assertNear(expected: ContentBounds, actual: ContentBounds, tolerance: Float = 0.001f) {
        val near = listOf(
            expected.left to actual.left,
            expected.top to actual.top,
            expected.right to actual.right,
            expected.bottom to actual.bottom,
        ).all { (want, got) -> kotlin.math.abs(want - got) <= tolerance }
        assertTrue(near, "expected $expected but was $actual")
    }

    @Test
    fun `content bounds are fractions of the page and cannot be empty or outside it`() {
        assertThrows(IllegalArgumentException::class.java) { ContentBounds(0.5f, 0f, 0.5f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { ContentBounds(0f, 0.6f, 1f, 0.4f) }
        assertThrows(IllegalArgumentException::class.java) { ContentBounds(0f, 0.5f, 1f, 0.5f) }
        assertThrows(IllegalArgumentException::class.java) { ContentBounds(-0.1f, 0f, 1f, 1f) }
        assertThrows(IllegalArgumentException::class.java) { ContentBounds(0f, 0f, 1f, 1.1f) }
    }

    @Test
    fun `ordinary pages are cropped to the body text of their side of the book`() {
        val plan = cropPlan(bookOf(20))

        assertNear(evenBody, plan.cropFor(PageIndex(4), evenBody))
        assertNear(oddBody, plan.cropFor(PageIndex(5), oddBody))
    }

    @Test
    fun `a few unusual pages do not loosen the crop of the ordinary ones`() {
        val plan = cropPlan(bookOf(40, special = mapOf(10 to chapterOpener, 20 to chapterOpener)))

        assertNear(evenBody, plan.cropFor(PageIndex(4), evenBody))
    }

    @Test
    fun `a page whose content reaches beyond the body is never cut`() {
        val plan = cropPlan(bookOf(40, special = mapOf(10 to chapterOpener)))

        val crop = plan.cropFor(PageIndex(10), chapterOpener)

        assertNear(ContentBounds(0.19f, 0.03f, 0.96f, 0.95f), crop)
    }

    @Test
    fun `a blank page takes the body crop of its side`() {
        val plan = cropPlan(bookOf(20, special = mapOf(6 to null)))

        assertNear(evenBody, plan.cropFor(PageIndex(6), null))
    }

    @Test
    fun `facing pages get crops of the same size so their text matches`() {
        val narrowOdd = ContentBounds(0.20f, 0.10f, 0.70f, 0.90f)
        val pages = (0 until 20).associate { PageIndex(it) to if (it % 2 == 0) evenBody else narrowOdd }
        val plan = cropPlan(pages)

        val even = plan.cropFor(PageIndex(4), evenBody)
        val odd = plan.cropFor(PageIndex(5), narrowOdd)

        assertEquals(0.70f, even.width, 0.001f)
        assertEquals(0.87f, even.height, 0.001f)
        assertEquals(0.70f, odd.width, 0.001f)
        assertEquals(0.87f, odd.height, 0.001f)
        assertEquals(0.10f, odd.left, 0.001f)
        assertEquals(0.065f, odd.top, 0.001f)
        assertTrue(odd.left <= narrowOdd.left && odd.right >= narrowOdd.right, "the odd page is not cut: $odd")
    }

    @Test
    fun `when nothing was measured the whole page is shown`() {
        val plan = cropPlan(mapOf(PageIndex(0) to null, PageIndex(1) to null))

        assertEquals(ContentBounds.WHOLE_PAGE, plan.cropFor(PageIndex(0), null))
        assertNear(evenBody, plan.cropFor(PageIndex(1), evenBody))
    }

    @Test
    fun `a little breathing room is added around the content without leaving the page`() {
        assertNear(ContentBounds(0.18f, 0.07f, 0.90f, 0.96f), evenBody.padded(0.01f))
        assertEquals(ContentBounds.WHOLE_PAGE, ContentBounds(0.005f, 0.005f, 0.995f, 0.995f).padded(0.01f))
    }

    @Test
    fun `a long book is measured from an even spread of pages from both sides`() {
        val sample = pagesToMeasure(PageCount(373), limit = 40)

        assertTrue(sample.size in 30..40, "sample size ${sample.size}")
        assertEquals(sample.sortedBy { it.value }, sample)
        assertEquals(sample.distinct(), sample)
        assertTrue(sample.count { it.value % 2 == 0 } >= 10 && sample.count { it.value % 2 == 1 } >= 10)
        assertTrue(sample.last().value > 330 && sample.first().value < 20)
    }

    @Test
    fun `a short book is measured whole`() {
        assertEquals((0 until 5).map(::PageIndex), pagesToMeasure(PageCount(5), limit = 40))
    }
}
