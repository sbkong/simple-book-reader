package com.irochi.simplebookreader.app

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.settings.SamplePages
import com.irochi.simplebookreader.app.settings.sampleWords
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.PixelSize
import java.io.File
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The app's own sample book: its words in every language the app speaks, and its pages, which
 * are really drawn here and their pixels looked at.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class SampleBookTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val words = sampleWords(context.resources.openRawResource(R.raw.sample_book).bufferedReader().readText())
    private val pages = SamplePages(words)
    private val box = PixelSize(420, 594)

    private fun drawn(page: Int, crop: Boolean = false, into: PixelSize = box): Bitmap =
        runBlocking { pages.render(PageIndex(page), into, crop, highlight = null) }!!

    /** How many of the picture's pixels are ink, and not paper. */
    private fun ink(picture: Bitmap, across: IntRange? = null, down: IntRange? = null) =
        (across ?: (0 until picture.width)).sumOf { x ->
            (down ?: (0 until picture.height)).count { y -> android.graphics.Color.red(picture.getPixel(x, y)) < DIM }
        }

    @Test
    fun theBookIsReadFromItsTextTheCoverFirstThenTheChapterAndItsPassages() {
        val read = sampleWords("  A Book \n\nIts Author\nWhat this is\n\n# The First Chapter \n\nOne.\n\n Two. \n")

        assertEquals(listOf("A Book", "Its Author", "What this is"), listOf(read.title, read.author, read.note))
        assertEquals("The First Chapter", read.chapter)
        assertEquals(listOf("One.", "Two."), read.passages)

        val cutShort = sampleWords("Only a name")
        val left = listOf(cutShort.title, cutShort.author, cutShort.note, cutShort.chapter)
        assertEquals(listOf("Only a name", "", "", ""), left)
        assertEquals(emptyList<String>(), cutShort.passages)
    }

    @Test
    fun theBookIsThereInEveryLanguageOfTheAppWithTheSameNumberOfPassages() {
        val all = File("src/main/res").listFiles { folder -> folder.name.startsWith("raw") }
        val folders = all.orEmpty().sortedBy { it.name }
        assertEquals(listOf("raw", "raw-es", "raw-ko", "raw-pt-rBR", "raw-pt-rPT", "raw-zh"), folders.map { it.name })

        folders.forEach { folder ->
            val book = sampleWords(File(folder, "sample_book.txt").readText())
            val whole = listOf(book.title, book.author, book.note, book.chapter)
            assertTrue("${folder.name}: $whole", whole.all { it.isNotBlank() })
            assertEquals(folder.name, 15, book.passages.size)
            assertFalse("${folder.name}: no passage is a chapter's name", book.passages.any { it.startsWith("#") })
        }
    }

    @Test
    fun theBookHasACoverAndPagesOfTextInTheShapeOfAPaperback() = runBlocking {
        assertTrue("a cover and several pages: ${pages.pageCount}", pages.pageCount.value in 4..30)
        assertEquals(List(pages.pageCount.value) { 594f / 420f }, pages.pageShapes(cropMargins = false))
        assertEquals(words.chapter, pages.outline().single().title)
        assertEquals("the chapter begins after the cover", PageIndex(1), pages.outline().single().target)
        assertEquals(ContentBounds.WHOLE_PAGE, pages.partShown(PageIndex(1), cropMargins = false))
    }

    @Test
    fun aPageIsDrawnAsLargeAsAskedWithItsTextInsideItsMargins() {
        val page = drawn(1)

        assertEquals(420 to 594, page.width to page.height)
        assertTrue("there is text on it: ${ink(page)}", ink(page) > 2000)
        assertEquals("nothing in the left margin", 0, ink(page, across = 0 until 55))
        assertEquals("nor in the top margin", 0, ink(page, down = 0 until 60))
        assertEquals("nor at the foot, where a page number might be", 0, ink(page, down = 535 until 594))

        val twice = drawn(1, into = PixelSize(840, 1188))
        assertEquals(840 to 1188, twice.width to twice.height)
        val wide = drawn(1, into = PixelSize(2000, 594))
        assertEquals("it keeps its shape in a box of another shape", 420 to 594, wide.width to wide.height)
        assertEquals(1 to 1, drawn(1, into = PixelSize(0, 0)).let { it.width to it.height })
    }

    @Test
    fun theCoverSaysTheBooksNameAndEveryPageOfTextIsFull() {
        val cover = drawn(0)
        assertTrue("the name stands in the upper half: ${ink(cover)}", ink(cover, down = 150 until 300) > 300)
        assertEquals("and nothing at the foot", 0, ink(cover, down = 500 until 594))

        val last = pages.pageCount.value - 1
        (1 until last).forEach { number ->
            val page = drawn(number)
            assertTrue("page $number runs to the foot of its text block", ink(page, down = 480 until 530) > 50)
        }
        assertTrue("the last page has what is left", ink(drawn(last)) > 100)
        assertEquals("a page the book has not got is blank", 0, ink(drawn(last + 5)))
    }

    @Test
    fun withTheMarginsLeftOutThePageIsItsTextBlockAlone() = runBlocking {
        val part = pages.partShown(PageIndex(1), cropMargins = true)
        assertEquals(60f / 420f, part.left, 0.001f)
        assertEquals(66f / 594f, part.top, 0.001f)
        assertEquals(360f / 420f, part.right, 0.001f)
        assertEquals(528f / 594f, part.bottom, 0.001f)

        val block = drawn(1, crop = true, into = PixelSize(300, 462))
        assertEquals(300 to 462, block.width to block.height)
        assertTrue("the text begins at its very edge", ink(block, across = 0 until 30) > 20)
        assertEquals(listOf(462f / 300f), pages.pageShapes(cropMargins = true).distinct())
    }

    @Test
    fun theSampleBookNeedsNoPasswordHasNoNotesOfItsOwnAndNoTextToFindOrMark() = runBlocking {
        assertFalse(pages.needsPassword())
        assertTrue(pages.unlock("anything", forGood = false))
        assertFalse(pages.signed())
        assertEquals(emptyList<Any>(), pages.annotations.on(PageIndex(1)))
        pages.annotations.hide(emptySet())
        assertEquals(emptyList<Any>(), pages.search("heaven").toList())
        val marked = pages.textBoxesBetween(PageIndex(1), PagePoint(0.2f, 0.2f), PagePoint(0.8f, 0.2f), emptyList())
        assertEquals(emptyList<ContentBounds>(), marked)
        pages.close()
    }

    private companion object {
        const val DIM = 128
    }
}
