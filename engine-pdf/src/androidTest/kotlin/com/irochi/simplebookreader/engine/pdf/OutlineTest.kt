package com.irochi.simplebookreader.engine.pdf

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.reading.TocEntry
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class OutlineTest {
    private fun asset(name: String): File {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val file = File(instrumentation.targetContext.filesDir, name)
        instrumentation.context.assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    @Test
    fun thePdfOutlineIsReadInOrderWithItsNestingPagesAndKoreanTitles() = runTest {
        val contents = PdfPageRenderer(asset("outline.pdf").path).use { it.outline() }

        assertEquals(
            listOf(
                TocEntry("Chapter 1", 0, PageIndex(0)),
                TocEntry("Section 1.1", 1, PageIndex(1)),
                TocEntry("Chapter 2", 0, PageIndex(3)),
                TocEntry("3장 한글 제목", 0, PageIndex(4)),
            ),
            contents,
        )
    }

    @Test
    fun aPdfWithoutAnOutlineOrThatCannotBeOpenedHasNoContents() = runTest {
        assertEquals(emptyList<TocEntry<PageIndex>>(), PdfPageRenderer(SamplePdf.withPages(3).path).use { it.outline() })
        assertEquals(emptyList<TocEntry<PageIndex>>(), PdfPageRenderer(SamplePdf.garbage().path).use { it.outline() })
    }
}
