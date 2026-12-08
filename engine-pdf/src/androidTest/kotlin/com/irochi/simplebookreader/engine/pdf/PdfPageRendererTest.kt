package com.irochi.simplebookreader.engine.pdf

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.PixelSize
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PdfPageRendererTest {
    @Test
    fun aPageIsDrawnAsLargeAsFitsInTheBox() = runTest {
        PdfPageRenderer(SamplePdf.withPages(2).path).use { renderer ->
            val bitmap = checkNotNull(renderer.render(PageIndex(1), PixelSize(200, 600)))

            assertEquals(200, bitmap.width)
            assertEquals(300, bitmap.height)
            assertEquals("inside the square", Color.BLACK, bitmap.getPixel(75, 75))
            assertEquals("outside the square", Color.WHITE, bitmap.getPixel(150, 200))
        }
    }

    @Test
    fun whatCannotBeDrawnGivesNoImage() = runTest {
        PdfPageRenderer(SamplePdf.withPages(1).path).use { renderer ->
            assertNull("page beyond the end", renderer.render(PageIndex(1), PixelSize(200, 600)))
            assertNull("empty box", renderer.render(PageIndex(0), PixelSize(0, 600)))
        }
        PdfPageRenderer(SamplePdf.garbage().path).use { renderer ->
            assertNull("not a pdf", renderer.render(PageIndex(0), PixelSize(200, 600)))
        }
    }

    @Test
    fun aClosedRendererDrawsNothing() = runTest {
        val renderer = PdfPageRenderer(SamplePdf.withPages(1).path)
        renderer.close()

        assertNull(renderer.render(PageIndex(0), PixelSize(200, 600)))
    }
}
