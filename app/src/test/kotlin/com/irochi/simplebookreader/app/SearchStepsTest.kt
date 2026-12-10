package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Snippet
import com.irochi.simplebookreader.domain.reading.TextRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Stepping from one search match to the next on the page, without going back to the list. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class SearchStepsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(10), 1L)
    private val foxes = listOf(
        SearchHit(PageIndex.ofPageNumber(2), TextRange(16, 3), Snippet("The quick brown fox jumps", TextRange(16, 3))),
        SearchHit(PageIndex.ofPageNumber(7), TextRange(9, 3), Snippet("A second Fox appears", TextRange(9, 3))),
        SearchHit(PageIndex.ofPageNumber(9), TextRange(2, 3), Snippet("A fox at the end", TextRange(2, 3))),
    )
    private val pages = FakePages(hits = foxes)
    private val storage =
        ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
    private val tools = ReaderTools(
        openPages = { pages },
        onExport = { _, _ -> },
        deskFor = { book, file ->
            AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), InMemoryPens())
        },
    )

    private fun findFoxesAndPick(snippet: String) {
        runBlocking { library.add(book) }
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_search)).performClick()
        compose.onNodeWithTag(BookTags.SEARCH_FIELD).performTextInput("fox")
        compose.onNodeWithContentDescription(context.getString(R.string.search_go)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(snippet).performClick()
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun indicator() = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR)

    private fun count(number: Int) = context.getString(R.string.search_found_of, number, foxes.size)

    @Test
    fun theMatchChosenIsShownWithItsNumberAndTheNextOneIsAStepAway() {
        findFoxesAndPick("The quick brown fox jumps")
        indicator().assertTextEquals("2 / 10")
        compose.onNodeWithText(count(1)).assertIsDisplayed()

        tap(BookTags.FOUND_NEXT)

        indicator().assertTextEquals("7 / 10")
        compose.onNodeWithText(count(2)).assertIsDisplayed()
        val marked = pages.highlights[PageIndex.ofPageNumber(7)]
        assertEquals("the second match is the one marked now", TextRange(9, 3), marked)
    }

    @Test
    fun steppingBackGoesToTheMatchBeforeAndStopsAtTheFirst() {
        findFoxesAndPick("A second Fox appears")
        compose.onNodeWithText(count(2)).assertIsDisplayed()

        tap(BookTags.FOUND_PREVIOUS)

        indicator().assertTextEquals("2 / 10")
        compose.onNodeWithText(count(1)).assertIsDisplayed()
        compose.onNodeWithTag(BookTags.FOUND_PREVIOUS).assertIsNotEnabled()
        compose.onNodeWithTag(BookTags.FOUND_NEXT).assertIsEnabled()
    }

    @Test
    fun thereIsNoStepPastTheLastMatch() {
        findFoxesAndPick("A fox at the end")

        compose.onNodeWithText(count(3)).assertIsDisplayed()
        compose.onNodeWithTag(BookTags.FOUND_NEXT).assertIsNotEnabled()
        compose.onNodeWithTag(BookTags.FOUND_PREVIOUS).assertIsEnabled()
    }

    @Test
    fun beingDoneWithTheSearchTakesTheBarAndTheMarkAway() {
        findFoxesAndPick("The quick brown fox jumps")
        assertEquals(TextRange(16, 3), pages.highlights[PageIndex.ofPageNumber(2)])

        tap(BookTags.FOUND_CLOSE)

        compose.onNodeWithTag(BookTags.FOUND_BAR).assertDoesNotExist()
        assertNull("the page is drawn again without the mark", pages.highlights[PageIndex.ofPageNumber(2)])
        indicator().assertTextEquals("2 / 10")
    }

    @Test
    fun thereIsNoBarUntilAMatchIsChosen() {
        runBlocking { library.add(book) }
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()

        compose.onNodeWithTag(BookTags.FOUND_BAR).assertDoesNotExist()
    }
}
