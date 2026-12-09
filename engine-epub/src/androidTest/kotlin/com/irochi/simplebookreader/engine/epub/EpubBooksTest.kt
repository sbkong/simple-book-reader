package com.irochi.simplebookreader.engine.epub

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.ProbeResult
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.reading.PixelSize
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EpubBooksTest {
    private val books = EpubBooks(InstrumentationRegistry.getInstrumentation().targetContext)

    private fun stored(file: File) = StoredBookFile(file.path)

    @Test
    fun aReadableEpubIsMeasuredInPositionsAndALongerBookHasMore() = runTest {
        val short = books.probe(stored(SampleEpub.withChapters(2)), BookFormat.EPUB)
        val long = books.probe(stored(SampleEpub.withChapters(8)), BookFormat.EPUB)

        val shortLength = (short as ProbeResult.Readable).pageCount.value
        val longLength = (long as ProbeResult.Readable).pageCount.value
        assertTrue("at least one position per chapter: $shortLength", shortLength >= 2)
        assertTrue("$longLength > $shortLength", longLength > shortLength)
    }

    @Test
    fun aBookWhoseTextIsLockedByItsSellerIsReportedAsSuchAndScrambledExtrasAloneAreNot() = runTest {
        val locked = books.probe(stored(SampleEpub.lockedBySeller()), BookFormat.EPUB)
        val scrambled = books.probe(stored(SampleEpub.withScrambledExtras()), BookFormat.EPUB)

        assertEquals(ProbeResult.RightsProtected, locked)
        assertTrue("fonts are ordinarily scrambled in books anyone may read: $scrambled", scrambled is ProbeResult.Readable)
    }

    @Test
    fun aFileThatIsNotAnEpubIsReportedAsCorrupted() = runTest {
        assertEquals(ProbeResult.Corrupted, books.probe(stored(SampleEpub.garbage()), BookFormat.EPUB))
        assertEquals(ProbeResult.Corrupted, books.probe(StoredBookFile("/does/not/exist.epub"), BookFormat.EPUB))
    }

    @Test
    fun theCoverOfAnEpubIsItsCoverImageFittedToTheBox() = runTest {
        val image = checkNotNull(books.coverImage(stored(SampleEpub.withChapters(2)), PixelSize(360, 540)))

        assertTrue("fits the box: ${image.width}x${image.height}", image.width <= 360 && image.height <= 540)
        assertEquals("keeps the cover's 2:3 shape", image.width * 3, image.height * 2)
        val middle = image.getPixel(image.width / 2, image.height / 2)
        assertTrue("red like the cover", Color.red(middle) > 200 && Color.blue(middle) < 60)
    }

    @Test
    fun anEpubWithoutACoverImageOrAFileThatCannotBeOpenedHasNoCover() = runTest {
        assertNull(books.coverImage(stored(SampleEpub.withChapters(2, cover = false)), PixelSize(360, 540)))
        assertNull(books.coverImage(stored(SampleEpub.garbage()), PixelSize(360, 540)))
    }
}
