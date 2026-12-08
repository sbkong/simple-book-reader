package com.irochi.simplebookreader.engine.pdf

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.irochi.simplebookreader.domain.reading.PixelSize
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfCoverImageTest {
    @Test
    fun theCoverOfAPdfIsItsFirstPageFittedToTheBox() = runTest {
        val image = checkNotNull(pdfCoverImage(SamplePdf.withPages(3).path, PixelSize(360, 540)))

        assertEquals(360, image.width)
        assertEquals(540, image.height)
        assertEquals("the square is drawn", Color.BLACK, image.getPixel(360 * 150 / 400, 540 * 150 / 600))
        assertEquals("the paper is white", Color.WHITE, image.getPixel(360 * 300 / 400, 540 * 400 / 600))
    }

    @Test
    fun aFileThatCannotBeOpenedHasNoCoverImage() = runTest {
        assertNull(pdfCoverImage(SamplePdf.garbage().path, PixelSize(360, 540)))
    }
}
