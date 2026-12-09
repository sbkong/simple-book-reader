package com.irochi.simplebookreader.engine.pdf

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.Spacing
import com.irochi.simplebookreader.domain.reading.TextRange
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextSearchTest {
    private val book = SamplePdf.withText(
        listOf(
            listOf("The quick brown fox", "jumps over the lazy dog"),
            listOf("Nothing to see here"),
            listOf("A second Fox appears", "이번 장은 강화 학습을 다룹니다"),
        ),
    )

    /** Rows and columns of the bitmap that hold highlight yellow. */
    private fun yellow(bitmap: Bitmap): List<Pair<Int, Int>> {
        val found = mutableListOf<Pair<Int, Int>>()
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.red(pixel) > 200 && Color.green(pixel) > 190 && Color.blue(pixel) < 170) found += x to y
            }
        }
        return found
    }

    @Test
    fun theTextOfAPageCanBeRead() = runTest {
        PdfPageRenderer(book.path).use { renderer ->
            val text = renderer.text(PageIndex(0))

            assertTrue("first line in: $text", text.contains("The quick brown fox"))
            assertTrue("second line in: $text", text.contains("jumps over the lazy dog"))
            assertEquals("", renderer.text(PageIndex(9)))
        }
    }

    @Test
    fun searchingFindsEveryMatchInBookOrderWithItsPageAndSurroundingText() = runTest {
        val hits = PdfPageRenderer(book.path).use { it.search("fox").toList() }

        assertEquals(listOf(PageIndex(0), PageIndex(2)), hits.map { it.target })
        assertTrue("snippet: ${hits[0].snippet.text}", hits[0].snippet.text.contains("quick brown fox"))
        val second = hits[1].snippet
        assertEquals("Fox", second.text.substring(second.match.start, second.match.end))
    }

    @Test
    fun koreanTextIsFound() = runTest {
        val hits = PdfPageRenderer(book.path).use { it.search("강화 학습").toList() }

        assertEquals(listOf(PageIndex(2)), hits.map { it.target })
    }

    @Test
    fun wordsThatRunOverTheEndOfALineAreFoundAndMarkedOnBothLines() = runTest {
        val wrapped = SamplePdf.withText(listOf(listOf("deep lear", "ning is fun")), "wrapped.pdf")

        PdfPageRenderer(wrapped.path).use { renderer ->
            val hit = renderer.search("learning").toList().single()
            val box = PixelSize(SamplePdf.PAGE_WIDTH, SamplePdf.PAGE_HEIGHT)
            val rows = yellow(checkNotNull(renderer.render(PageIndex(0), box, highlight = hit.range))).map { it.second }

            assertEquals(PageIndex(0), hit.target)
            assertTrue("marked on the first line, rows $rows", rows.any { it < SamplePdf.FIRST_LINE })
            assertTrue("and on the second", rows.any { it > SamplePdf.FIRST_LINE + SamplePdf.LINE_STEP / 2 })
            assertEquals("a space that is not in the book", 0, renderer.search("deep learn ing").toList().size)
            val loose = renderer.search("deep learn ing", spacing = Spacing.IGNORED).toList()
            assertEquals("unless spacing is ignored", 1, loose.size)
        }
    }

    @Test
    fun aWordHyphenatedAtTheEndOfALineIsFoundAsOneWord() = runTest {
        val hyphenated = SamplePdf.withText(listOf(listOf("we study deep lear-", "ning today")), "hyphenated.pdf")

        PdfPageRenderer(hyphenated.path).use { renderer ->
            val text = renderer.text(PageIndex(0))
            assertEquals("as the page gives it: ${text.map { it.code }}", 1, renderer.search("learning").toList().size)
            assertEquals(1, renderer.search("deep learning today").toList().size)
        }
    }

    @Test
    fun wordsThatAreNotInTheBookAndEmptySearchesFindNothing() = runTest {
        PdfPageRenderer(book.path).use { renderer ->
            assertEquals(0, renderer.search("wolf").toList().size)
            assertEquals(0, renderer.search("  ").toList().size)
        }
        assertEquals(0, PdfPageRenderer(SamplePdf.garbage().path).use { it.search("fox").toList() }.size)
    }

    @Test
    fun aMatchIsDrawnHighlightedWhereItsTextIs() = runTest {
        PdfPageRenderer(book.path).use { renderer ->
            val box = PixelSize(SamplePdf.PAGE_WIDTH, SamplePdf.PAGE_HEIGHT)
            val hit = renderer.search("lazy").toList().single()
            val plain = checkNotNull(renderer.render(hit.target, box))
            val marked = checkNotNull(renderer.render(hit.target, box, highlight = hit.range))

            assertEquals(0, yellow(plain).size)
            val painted = yellow(marked)
            assertTrue("something is highlighted", painted.size > 50)
            // "lazy" is on the second line: its baseline is at y = 140 and the text is 20 high.
            assertTrue("on the second line: rows ${painted.minOf { it.second }}..${painted.maxOf { it.second }}",
                painted.all { it.second in 110..150 })
            assertTrue("not at the start of the line: column ${painted.minOf { it.first }}",
                painted.minOf { it.first } > SamplePdf.TEXT_LEFT + 60)
        }
    }

    @Test
    fun aMatchIsStillHighlightedWhenMarginsAreCropped() = runTest {
        PdfPageRenderer(book.path).use { renderer ->
            val hit = renderer.search("quick").toList().single()

            val marked = checkNotNull(
                renderer.render(hit.target, PixelSize(600, 600), cropMargins = true, highlight = hit.range),
            )

            assertTrue("something is highlighted", yellow(marked).size > 50)
            assertEquals(TextRange(hit.range.start, 5), hit.range)
        }
    }
}
