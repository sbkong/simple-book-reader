package com.simplebookreader.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ApplicationProvider
import com.simplebookreader.app.reader.ReaderScreen
import com.simplebookreader.app.reader.ReaderTags
import com.simplebookreader.app.reader.ReaderViewModel
import com.simplebookreader.domain.PageIndex
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReaderScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val positions = InMemoryReadingPositions()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private var closes = 0

    private fun show(pages: FakePages = FakePages()) {
        val viewModel = ReaderViewModel(book.id, library, positions)
        compose.setContent { ReaderScreen(viewModel, openPages = { pages }, onClose = { closes++ }) }
    }

    private fun indicator() = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR)

    private fun page() = compose.onNodeWithTag(ReaderTags.PAGE)

    @Test
    fun aBookOpensWithItsTitleOnThePageWhereReadingStopped() {
        runBlocking { library.add(book) }
        positions.pages[book.id] = PageIndex(1)
        show()

        compose.onNodeWithText("Deep Learning").assertIsDisplayed()
        indicator().assertTextEquals("2 / 3")
    }

    @Test
    fun swipingTurnsPagesLikeABook() {
        runBlocking { library.add(book) }
        show()

        page().performTouchInput { swipeLeft() }
        indicator().assertTextEquals("2 / 3")
        page().performTouchInput { swipeRight() }
        indicator().assertTextEquals("1 / 3")
        assertEquals(PageIndex(0), positions.pages[book.id])
    }

    @Test
    fun tappingTheSidesTurnsPagesAndTheMiddleDoesNot() {
        runBlocking { library.add(book) }
        show()

        page().performTouchInput { click(Offset(width * 0.9f, height / 2f)) }
        indicator().assertTextEquals("2 / 3")
        page().performTouchInput { click(Offset(width / 2f, height / 2f)) }
        indicator().assertTextEquals("2 / 3")
        page().performTouchInput { click(Offset(width * 0.1f, height / 2f)) }
        indicator().assertTextEquals("1 / 3")
    }

    @Test
    fun aPageThatCannotBeDrawnSaysSo() {
        runBlocking { library.add(book) }
        show(FakePages(drawable = false))

        compose.onNodeWithText(context.getString(R.string.reader_cannot_draw)).assertIsDisplayed()
    }

    @Test
    fun aBookThatIsGoneSaysSo() {
        show()

        compose.onNodeWithText(context.getString(R.string.reader_missing)).assertIsDisplayed()
    }

    @Test
    fun theBackButtonLeavesTheBookAndItsPagesAreReleased() {
        runBlocking { library.add(book) }
        val pages = FakePages()
        var showing by mutableStateOf(true)
        val viewModel = ReaderViewModel(book.id, library, positions)
        compose.setContent {
            if (showing) ReaderScreen(viewModel, { pages }, onClose = { closes++ })
        }

        compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
        assertEquals(1, closes)

        assertFalse(pages.closed)
        showing = false
        compose.waitForIdle()
        assertTrue(pages.closed)
    }
}
