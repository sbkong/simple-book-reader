package com.irochi.simplebookreader.engine.pdf

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.PixelSize
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The sample page is 400 x 600 with one black square from (100,100) to (200,200). */
@RunWith(AndroidJUnit4::class)
class MarginCropTest {
    private fun open(file: File): PdfiumDocument =
        (PdfiumDocument.open(file.path) as PdfOpenResult.Opened).document

    private fun blackShare(bitmap: Bitmap): Float {
        var black = 0
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (Color.red(bitmap.getPixel(x, y)) < DARK) black++
            }
        }
        return black.toFloat() / (bitmap.width * bitmap.height)
    }

    @Test
    fun theContentOfAPageIsFoundAsAFractionOfThePage() {
        open(SamplePdf.withPages(1)).use { document ->
            val bounds = checkNotNull(document.contentBounds(PageIndex(0)))

            assertEquals(0.25f, bounds.left, TOLERANCE)
            assertEquals(1f / 6, bounds.top, TOLERANCE)
            assertEquals(0.5f, bounds.right, TOLERANCE)
            assertEquals(1f / 3, bounds.bottom, TOLERANCE)
        }
    }

    @Test
    fun aBlankPageHasNoContent() {
        open(SamplePdf.blank(1)).use { assertNull(it.contentBounds(PageIndex(0))) }
    }

    @Test
    fun onlyTheChosenPartOfAPageIsDrawn() {
        val bitmap = Bitmap.createBitmap(50, 50, Bitmap.Config.ARGB_8888)

        open(SamplePdf.withPages(1)).use {
            it.render(PageIndex(0), bitmap, ContentBounds(0.26f, 0.18f, 0.49f, 0.32f))
        }

        assertEquals(1f, blackShare(bitmap), 0.001f)
    }

    @Test
    fun croppingMarginsMakesTheContentFillTheBox() = runTest {
        PdfPageRenderer(SamplePdf.withPages(6).path).use { renderer ->
            val whole = checkNotNull(renderer.render(PageIndex(3), PixelSize(300, 300)))
            val cropped = checkNotNull(renderer.render(PageIndex(3), PixelSize(300, 300), cropMargins = true))

            assertTrue("uncropped, the square is a small part: ${blackShare(whole)}", blackShare(whole) < 0.06f)
            assertTrue("cropped, the square fills most: ${blackShare(cropped)}", blackShare(cropped) > 0.7f)
            assertTrue("a little margin is kept: ${blackShare(cropped)}", blackShare(cropped) < 0.95f)
            assertTrue("the box is used: ${cropped.width}x${cropped.height}", maxOf(cropped.width, cropped.height) == 300)
        }
    }

    @Test
    fun aBookOfBlankPagesIsShownWholeWhenCropping() = runTest {
        PdfPageRenderer(SamplePdf.blank(3).path).use { renderer ->
            val cropped = checkNotNull(renderer.render(PageIndex(1), PixelSize(300, 300), cropMargins = true))

            assertEquals(200, cropped.width)
            assertEquals(300, cropped.height)
        }
    }

    private companion object {
        const val TOLERANCE = 0.012f
        const val DARK = 60
    }
}
