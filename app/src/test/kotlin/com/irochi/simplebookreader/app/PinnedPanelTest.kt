package com.irochi.simplebookreader.app

import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.SidePanel
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The side panel of an open book can be pinned: it then stands beside the book and stays while
 * the reader goes from place to place, until it is unpinned or shut.
 */
@Config(qualifiers = "w1280dp-h800dp-mdpi")
@RunWith(RobolectricTestRunner::class)
class PinnedPanelTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "A book", BookFormat.PDF, PageCount(10), 1L)

    private fun show() {
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { },
            deskFor = { book, file ->
                AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), InMemoryPens())
            },
        )
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun pinned() = compose.onAllNodesWithTag(BookTags.PANEL_PINNED).fetchSemanticsNodes().isNotEmpty()

    private fun page() = compose.onNodeWithTag(ReaderTags.PAGE)

    @Test
    fun pinnedThePanelStandsBesideTheBookAndStaysWhenTheBookIsTouched() {
        show()
        val whole = page().fetchSemanticsNode().boundsInRoot
        tap(BookTags.CONTENTS)
        assertFalse("it comes in over the book first", pinned())

        tap(BookTags.PANEL_PIN)

        assertTrue(pinned())
        val beside = page().fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag(BookTags.PANEL_PINNED).fetchSemanticsNode().boundsInRoot
        assertTrue("the book begins where the panel ends: $panel, $beside", beside.left >= panel.right)
        assertTrue("and has the rest of the screen: $whole, $beside", beside.right == whole.right)

        page().performTouchInput { click(center) }
        compose.waitForIdle()
        assertTrue("a touch on the book does not put it away", pinned())
    }

    @Test
    fun thePinOfAPinnedPanelUnpinsItAndTheBookHasTheWholeScreenAgain() {
        show()
        val whole = page().fetchSemanticsNode().boundsInRoot
        tap(BookTags.CONTENTS)
        tap(BookTags.PANEL_PIN)

        tap(BookTags.PANEL_PIN)

        assertFalse(pinned())
        assertEquals(whole, page().fetchSemanticsNode().boundsInRoot)
    }

    @Test
    fun theCrossAndTheListButtonAlsoPutAPinnedPanelAway() {
        show()
        tap(BookTags.CONTENTS)
        tap(BookTags.PANEL_PIN)
        tap(BookTags.PANEL_CLOSE)
        assertFalse(pinned())

        tap(BookTags.CONTENTS)
        tap(BookTags.PANEL_PIN)
        assertTrue(pinned())
        tap(BookTags.CONTENTS)
        assertFalse("the button that opens the panel puts a pinned one away", pinned())
    }

    @Test
    fun aPanelIsPinnedOrNotAndTheButtonOpensItOnlyWhileItIsNot() {
        val side = SidePanel()
        var shut = 0
        var opened = 0

        side.asked { opened++ }
        assertEquals(1, opened)
        assertFalse(side.pinned)

        side.pin { shut++ }
        assertTrue(side.pinned)
        assertEquals("the panel that lay over the book is put away", 1, shut)

        side.asked { opened++ }
        assertFalse(side.pinned)
        assertEquals("nothing was opened by the touch that unpinned", 1, opened)
    }
}
