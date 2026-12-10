package com.irochi.simplebookreader.app

import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.ExportOutcome
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportResult
import com.irochi.simplebookreader.engine.pdf.PdfBook
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Acceptance scenarios 1 (import), 2 (resume), 3 (spread), 4 (turning) and 9 (corrupted file), end to end. */
@HiltAndroidTest
@UninstallModules(StorageModule::class)
@RunWith(AndroidJUnit4::class)
class LibraryAndReaderAcceptanceTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    /** The library is forgotten after each test; the engines are the real ones. */
    @BindValue
    @JvmField
    val storage: LibraryStorage = LibraryStorage.inMemory(context)

    @Inject
    lateinit var container: AppContainer

    @Before
    fun buildTheApp() = hilt.inject()

    @After
    fun tearDown() = storage.close()

    @Test
    fun anImportedPdfShowsInTheLibraryAndReopensOnThePageWhereReadingStopped() {
        val result = import(pdfWithPages(3, "Deep Learning.pdf"))
        assertTrue("expected an import but got $result", result is ImportResult.Imported)
        val imported = (result as ImportResult.Imported).book
        assertTrue("the cover is saved at import", File(container.covers.locate(imported.id).path).length() > 0)

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary("Deep Learning").assertIsDisplayed().performClick()
            onePageAtATime()
            indicator().assertTextEquals("1 / 3")

            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
            indicator().assertTextEquals("2 / 3")
            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
            indicator().assertTextEquals("3 / 3")
            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeRight() }
            indicator().assertTextEquals("2 / 3")

            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
            bookInLibrary("Deep Learning").performClick()
            indicator().assertTextEquals("2 / 3")
        }
    }

    @Test
    fun twoPagesFaceEachOtherAndTheChoiceIsRememberedForTheBook() {
        import(pdfWithPages(5, "Spread.pdf"))

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary("Spread").performClick()
            compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
            compose.onNodeWithText(context.getString(R.string.view_spread)).performClick()
            indicator().assertTextEquals("1 / 5")
            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
            indicator().assertTextEquals("2-3 / 5")

            // Cropping margins redraws the same pages with the real engine and must not disturb the view.
            compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
            compose.onNodeWithText(context.getString(R.string.view_crop_margins)).performClick()
            indicator().assertTextEquals("2-3 / 5")

            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
            bookInLibrary("Spread").performClick()
            indicator().assertTextEquals("2-3 / 5")
        }
    }

    @Test
    fun aLongBookScrollsAsOneColumnInADarkLookAndReopensAtThePageReached() {
        import(pdfWithPages(30, "Long.pdf"))

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary("Long").performClick()
            compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
            compose.onNodeWithText(context.getString(R.string.view_continuous)).performClick()
            compose.onNodeWithTag(BookTags.THEME).performClick()
            compose.onNodeWithText(context.getString(R.string.theme_dark)).performClick()
            indicator().assertTextEquals("1 / 30")

            repeat(3) { compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeUp() } }
            compose.waitForIdle()
            val reached = indicator().fetchSemanticsNode().config[SemanticsProperties.Text].first().text
            assertTrue("scrolling moved past the first page: $reached", reached != "1 / 30")

            compose.onNodeWithTag(ReaderTags.PAGE).performScrollToIndex(20)
            indicator().assertTextEquals("21 / 30")
            // The page is drawn after the list has moved to it; a slow device takes a moment, and
            // until then the page may be there without being on screen yet.
            val page21 = ReaderTags.pageImage(PageIndex(20))
            compose.waitUntil(TIMEOUT_MILLIS) {
                runCatching { compose.onNodeWithTag(page21).assertIsDisplayed() }.isSuccess
            }

            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
            bookInLibrary("Long").performClick()
            indicator().assertTextEquals("21 / 30")
        }
    }

    @Test
    fun aBookmarkedPageIsListedAndCanBeReturnedToAfterReopeningTheBook() {
        import(pdfWithPages(5, "Marked.pdf"))

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary("Marked").performClick()
            onePageAtATime()
            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
            indicator().assertTextEquals("3 / 5")
            compose.onNodeWithTag(BookTags.BOOKMARK).performClick()

            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
            bookInLibrary("Marked").performClick()
            compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeRight() }
            indicator().assertTextEquals("2 / 5")

            compose.onNodeWithTag(BookTags.CONTENTS).performClick()
            compose.onNodeWithText(context.getString(R.string.book_bookmarks)).performClick()
            compose.onNodeWithText(context.getString(R.string.book_page, 3)).performClick()
            indicator().assertTextEquals("3 / 5")
        }
    }

    @Test
    fun searchingARealPdfListsTheMatchAndGoesToItsPage() {
        import(pdfWithText(listOf("Nothing here", "Still nothing", "The quick brown fox", "The end"), "Searchable.pdf"))

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary("Searchable").performClick()
            onePageAtATime()
            compose.onNodeWithTag(BookTags.CONTENTS).performClick()
            compose.onNodeWithText(context.getString(R.string.book_search)).performClick()
            compose.onNodeWithTag(BookTags.SEARCH_FIELD).performTextInput("FOX")
            compose.onNodeWithContentDescription(context.getString(R.string.search_go)).performClick()

            compose.waitUntil(TIMEOUT_MILLIS) {
                compose.onAllNodes(hasText("quick brown fox", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("quick brown fox", substring = true).performClick()
            indicator().assertTextEquals("3 / 4")
        }
    }

    @Test
    fun aLineDrawnWithThePenIsKeptByTheAppLeavesTheBooksFileAloneAndGoesIntoACopyHandedOut() {
        val book = (import(pdfWithPages(2, "Drawn.pdf")) as ImportResult.Imported).book
        val file = container.storage.files.locate(book.id, book.format).path
        val untouched = File(file).readBytes()

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary("Drawn").performClick()
            // Annotating begins with the pen in hand.
            compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
            compose.onNodeWithTag(AnnotateTags.tool(Tool.PEN)).assertIsSelected()
            compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).performTouchInput {
                swipe(Offset(width * 0.2f, height * 0.4f), Offset(width * 0.8f, height * 0.4f))
            }
            compose.onNodeWithTag(AnnotateTags.DONE).performScrollTo().performClick()

            compose.waitUntil(TIMEOUT_MILLIS) { drawnIn(book).isNotEmpty() }
            val line = (drawnIn(book).single() as PageAnnotation.Ink).stroke
            assertEquals(0.2f, line.points.first().x, 0.03f)
            assertEquals(0.8f, line.points.last().x, 0.03f)
            assertEquals(0.4f, line.points.last().y, 0.03f)
            assertEquals("nothing is written into the book's file", 0, inFile(file).size)
            assertArrayEquals(untouched, File(file).readBytes())

            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
            bookInLibrary("Drawn").performClick()
            indicator().assertTextEquals("1 / 2")
            assertEquals("it is still there on reopening, once", 1, drawnIn(book).size)

            val out = File(context.cacheDir, "drawn-out.pdf")
            assertEquals(ExportOutcome.WITH_NOTES, exported(book, out))
            val written = (inFile(out.path).single().annotation as PageAnnotation.Ink).stroke
            assertEquals(0.2f, written.points.first().x, 0.03f)
            assertEquals(0.8f, written.points.last().x, 0.03f)
            assertArrayEquals("exporting only reads the book", untouched, File(file).readBytes())
        }
    }

    /** Exports the book to a file the way the app does once the reader has chosen a place, and says how it went. */
    private fun exported(book: Book, to: File, signed: Boolean = false): ExportOutcome {
        var outcome: ExportOutcome? = null
        val settled = { Job().apply { complete() } }
        container.exporter.export(ExportRequest(book, signed, settled), Uri.fromFile(to).toString()) { outcome = it }
        compose.waitUntil(TIMEOUT_MILLIS) { outcome != null }
        return checkNotNull(outcome)
    }

    /** What the reader has drawn in the book, as the app keeps it. */
    private fun drawnIn(book: Book): List<PageAnnotation> = runBlocking { storage.annotationJournal.waiting(book.id) }

    /** What is inside the book's file right now, read with a fresh look at the file. */
    private fun inFile(path: String) = runBlocking { PdfBook(path).use { it.annotations.on(PageIndex(0)) } }

    @Test
    fun theSameFilePickedAgainIsRecognisedEvenAfterItsCopyWasAnnotatedAndCanBeAddedUnderAnotherName() {
        val picked = pdfWithPages(2, "Twice.pdf")
        val first = (import(picked) as ImportResult.Imported).book
        val line = com.irochi.simplebookreader.domain.annotation.Stroke(
            listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f)),
            com.irochi.simplebookreader.domain.annotation.InkColor(0xFF000000.toInt()),
            0.01f,
            com.irochi.simplebookreader.domain.annotation.PenKind.PEN,
        )
        val copy = container.storage.files.locate(first.id, first.format).path
        // The library's copy is made to differ from the file picked, as a book unlocked for good differs.
        val changed = File("$copy.changed")
        val added = listOf(PageAnnotation.Ink(PageIndex(0), line))
        assertTrue(runBlocking { PdfBook(copy).use { it.annotations.copyTo(changed.path, emptySet(), added) } })
        assertTrue(changed.renameTo(File(copy)))

        val again = import(picked)

        assertEquals(ImportResult.AlreadyInLibrary(first, "Twice (2)"), again)
        assertEquals(1, runBlocking { storage.library.books().first() }.size)

        val candidate = ImportCandidate(picked.name, android.net.Uri.fromFile(picked).toString())
        val second = runBlocking { container.importBook(candidate, underTitle = "Twice (2)") }
        assertTrue(second is ImportResult.Imported)
        assertEquals(setOf("Twice", "Twice (2)"), runBlocking { storage.library.books().first() }.map { it.title }.toSet())
    }

    @Test
    fun aCorruptedFileIsRefusedAndTheLibraryStaysEmpty() {
        val broken = File(context.cacheDir, "broken.pdf").apply { writeText("this is not a pdf") }

        assertEquals(ImportResult.Corrupted, import(broken))

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText(context.getString(R.string.library_empty)).assertIsDisplayed()
        }
    }

    /** The library loads from the database after the screen appears, so wait for the book to show up. */
    private fun bookInLibrary(title: String): SemanticsNodeInteraction {
        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(title)
    }

    /**
     * These tests count single pages. On a wide screen held sideways a new book opens as facing
     * pages, so the one-page view is chosen first.
     */
    private fun onePageAtATime() {
        compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
        compose.onNodeWithText(context.getString(R.string.view_single)).performClick()
    }

    private fun indicator() = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR)

    private fun import(file: File): ImportResult = runBlocking {
        container.importBook(ImportCandidate(file.name, Uri.fromFile(file).toString()))
    }

    private fun pdfWithText(lines: List<String>, name: String): File {
        val file = File(context.cacheDir, name)
        val document = PdfDocument()
        val paint = android.graphics.Paint().apply { textSize = TEXT_SIZE }
        lines.forEachIndexed { index, line ->
            val page = document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create())
            page.canvas.drawText(line, TEXT_LEFT, TEXT_TOP, paint)
            document.finishPage(page)
        }
        file.outputStream().use { document.writeTo(it) }
        document.close()
        return file
    }

    private fun pdfWithPages(count: Int, name: String): File {
        val file = File(context.cacheDir, name)
        val document = PdfDocument()
        repeat(count) { index ->
            document.finishPage(document.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, index + 1).create()))
        }
        file.outputStream().use { document.writeTo(it) }
        document.close()
        return file
    }

    private companion object {
        const val PAGE_WIDTH = 400
        const val PAGE_HEIGHT = 600
        const val TIMEOUT_MILLIS = 5_000L
        const val TEXT_SIZE = 20f
        const val TEXT_LEFT = 40f
        const val TEXT_TOP = 100f
    }
}
