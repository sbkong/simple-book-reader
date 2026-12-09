package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.click
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
import com.irochi.simplebookreader.domain.reading.Zoom
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The padlock that keeps a book enlarged and placed the way the reader set it. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class ZoomLockTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val layouts = InMemoryReadingLayouts()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(5), 1L)
    private val storage = ReaderStorage(library, InMemoryReadingPositions(), layouts, InMemoryBookmarks())
    private val tools = ReaderTools(
        openPages = { FakePages() },
        onExport = { _, _ -> },
        deskFor = { book, file ->
            AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), InMemoryPens())
        },
    )

    private fun show() {
        runBlocking { library.add(book) }
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()
    }

    private fun page() = compose.onNodeWithTag(ReaderTags.PAGE)

    private fun indicator() = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR)

    private fun zoomPercent(): Int =
        page().fetchSemanticsNode().config[SemanticsProperties.StateDescription].removeSuffix("%").toInt()

    private fun pinchOpen() {
        page().performTouchInput {
            pinch(
                start0 = Offset(centerX - 20f, centerY),
                end0 = Offset(centerX - 120f, centerY),
                start1 = Offset(centerX + 20f, centerY),
                end1 = Offset(centerX + 120f, centerY),
            )
        }
        compose.waitForIdle()
    }

    private fun tapLock() {
        compose.onNodeWithTag(ReaderTags.ZOOM_LOCK).performClick()
        compose.waitForIdle()
    }

    private fun turnForward() {
        page().performTouchInput { click(Offset(width * 0.95f, height / 2f)) }
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    @Test
    fun lockingKeepsTheEnlargementForTheNextPagesAndForTheBook() {
        show()
        pinchOpen()
        val enlarged = zoomPercent()
        assertTrue("enlarged: $enlarged", enlarged > 150)
        compose.onNodeWithContentDescription(text(R.string.zoom_lock)).assertIsDisplayed()

        tapLock()

        compose.onNodeWithContentDescription(text(R.string.zoom_unlock)).assertIsDisplayed()
        assertEquals("the page itself does not move", enlarged, zoomPercent())
        val kept = layouts.layouts[book.id]?.lockedZoom
        assertNotNull("kept for the book", kept)
        turnForward()
        indicator().assertTextEquals("2 / 5")
        assertEquals("the next page comes up the same way", enlarged, zoomPercent())
    }

    @Test
    fun aLockedPageIsNotMovedByFingersAndASwipeTurnsItThoughItIsEnlarged() {
        show()
        pinchOpen()
        tapLock()
        val locked = zoomPercent()

        pinchOpen()
        assertEquals("spreading the fingers changes nothing", locked, zoomPercent())

        page().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        indicator().assertTextEquals("2 / 5")
    }

    @Test
    fun unlockingLeavesThePageAsItIsAndTheNextPageComesUpFitted() {
        show()
        pinchOpen()
        tapLock()
        val locked = zoomPercent()

        tapLock()

        assertNull(layouts.layouts[book.id]?.lockedZoom)
        assertEquals("still as it was", locked, zoomPercent())
        turnForward()
        assertEquals(100, zoomPercent())
    }

    @Test
    fun aBookOpensTheWayItWasLocked() {
        layouts.layouts[book.id] =
            ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT, lockedZoom = Zoom(2f, 0f, 0f))

        show()

        assertEquals(200, zoomPercent())
        compose.onNodeWithContentDescription(text(R.string.zoom_unlock)).assertIsDisplayed()
    }

    @Test
    fun aColumnOfPagesHasNoPadlock() {
        layouts.layouts[book.id] = ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT)

        show()

        compose.onNodeWithTag(ReaderTags.ZOOM_LOCK).assertDoesNotExist()
    }
}
