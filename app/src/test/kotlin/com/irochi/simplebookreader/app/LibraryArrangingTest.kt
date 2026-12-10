package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.library.LibraryActions
import com.irochi.simplebookreader.app.library.LibraryScreen
import com.irochi.simplebookreader.app.library.LibraryTags
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.app.library.ShelfActions
import com.irochi.simplebookreader.domain.library.Arrangement
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookOrder
import com.irochi.simplebookreader.domain.library.BookProbe
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportStorage
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ProbeResult
import com.irochi.simplebookreader.domain.library.Shelf
import com.irochi.simplebookreader.domain.library.ShelfLook
import com.irochi.simplebookreader.domain.library.ShelfMemory
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Finding a book by its title, putting the shelf in another order, and showing it as a list. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class LibraryArrangingTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val covers = NoCovers()
    private val shelves = ImportStorage(library, InMemoryBookFiles(), covers, InMemoryFingerprints())
    private val unreadable = BookProbe { _, _ -> ProbeResult.Corrupted }
    private val importBook = ImportBook(shelves, unreadable, { BookId("new") }, { 9L }, setOf(BookFormat.PDF))
    private val history = InMemoryHistory()

    /** Keeps the arrangement as the app's storage would. */
    private class Memory(var kept: Arrangement = Arrangement()) : ShelfMemory {
        override suspend fun remembered(): Shelf = Shelf.Everything

        override suspend fun remember(shelf: Shelf) = Unit

        override suspend fun arrangement(): Arrangement = kept

        override suspend fun remember(arrangement: Arrangement) {
            kept = arrangement
        }
    }

    private val memory = Memory()
    private val opened = mutableListOf<Book>()

    private val deep = Book(BookId("deep"), "Deep Learning", BookFormat.PDF, PageCount(373), addedAt = 10)
    private val atlas = Book(BookId("atlas"), "Atlas", BookFormat.PDF, PageCount(80), addedAt = 30)
    private val cooking = Book(BookId("cooking"), "Cooking for Two", BookFormat.EPUB, PageCount(1), addedAt = 20)

    private fun show() {
        runBlocking {
            listOf(deep, atlas, cooking).forEach { library.add(it) }
            history.opened(deep.id, 500)
        }
        val actions = LibraryActions(importBook, DeleteBook(shelves), InMemoryFolders(), history, shelf = memory)
        val viewModel = LibraryViewModel(library, actions)
        compose.setContent { LibraryScreen(viewModel, covers, ShelfActions({}, { opened += it })) }
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    /** The titles on the shelf as they are read: from the top down, and from left to right. */
    private fun shelfOrder(): List<String> = listOf(deep, atlas, cooking)
        .mapNotNull { book ->
            // A book read lately is also in the row above the shelf; the shelf's own is the lower one.
            val places = compose.onAllNodesWithText(book.title).fetchSemanticsNodes().map { it.positionInRoot }
            places.maxWithOrNull(compareBy({ it.y }, { it.x }))?.let { book.title to it }
        }
        .sortedWith(compareBy({ it.second.y }, { it.second.x }))
        .map { it.first }

    private fun choose(label: Int) {
        compose.onNodeWithTag(LibraryTags.ARRANGE).performClick()
        compose.onNodeWithText(text(label)).performClick()
        compose.waitForIdle()
    }

    @Test
    fun theShelfStartsWithTheBookAddedLastAndCanBePutInOtherOrders() {
        show()
        assertEquals(listOf("Atlas", "Cooking for Two", "Deep Learning"), shelfOrder())

        choose(R.string.order_read)
        assertEquals(listOf("Deep Learning", "Atlas", "Cooking for Two"), shelfOrder())
        assertEquals(BookOrder.READ, memory.kept.order)

        choose(R.string.order_title)
        assertEquals(listOf("Atlas", "Cooking for Two", "Deep Learning"), shelfOrder())

        choose(R.string.order_added)
        assertEquals(BookOrder.ADDED, memory.kept.order)
    }

    @Test
    fun lookingForATitleLeavesOnlyTheBooksThatHoldTheWordsUntilTheReaderStops() {
        show()

        compose.onNodeWithTag(LibraryTags.SEARCH).performClick()
        compose.onNodeWithTag(LibraryTags.SEARCH_FIELD).performTextInput("ing")
        compose.waitForIdle()

        assertEquals(listOf("Cooking for Two", "Deep Learning"), shelfOrder())
        compose.onNodeWithTag(LibraryTags.RECENT).assertDoesNotExist()

        compose.onNodeWithTag(LibraryTags.SEARCH_FIELD).performTextInput("x")
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.library_none_found)).assertIsDisplayed()

        compose.onNodeWithTag(LibraryTags.SEARCH_CLOSE).performClick()
        compose.waitForIdle()
        assertEquals(3, shelfOrder().size)
        compose.onNodeWithTag(LibraryTags.SEARCH_FIELD).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.library_title)).assertIsDisplayed()
    }

    @Test
    fun theShelfCanBeShownAsAListWhoseLinesOpenAndPickBooksLikeTheCovers() {
        show()

        choose(R.string.look_list)

        assertEquals(ShelfLook.LIST, memory.kept.look)
        compose.onNodeWithTag(LibraryTags.line(atlas.id)).assertIsDisplayed()
        assertEquals(listOf("Atlas", "Cooking for Two", "Deep Learning"), shelfOrder())
        compose.onNodeWithText(text(R.string.book_kind_epub)).assertIsDisplayed()

        compose.onNodeWithTag(LibraryTags.line(cooking.id)).performClick()
        assertEquals(listOf(cooking), opened)

        compose.onNodeWithTag(LibraryTags.line(atlas.id)).performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag(LibraryTags.STOP_PICKING).assertIsDisplayed()

        compose.onNodeWithTag(LibraryTags.STOP_PICKING).performClick()
        choose(R.string.look_grid)
        compose.onNodeWithTag(LibraryTags.line(atlas.id)).assertDoesNotExist()
        compose.onNodeWithText("Atlas").assertIsDisplayed()
    }

    @Test
    fun theLibraryOpensArrangedAsItWasLeft() {
        memory.kept = Arrangement(BookOrder.TITLE, ShelfLook.LIST)

        show()

        compose.onNodeWithTag(LibraryTags.line(deep.id)).assertIsDisplayed()
        assertEquals(listOf("Atlas", "Cooking for Two", "Deep Learning"), shelfOrder())
    }
}
