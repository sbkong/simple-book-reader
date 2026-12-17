package com.irochi.simplebookreader.app

import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsDisplayed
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
 * the reader goes from place to place, until it is unpinned or shut; shut, it comes back pinned.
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
    fun thePinOfAPinnedPanelUnpinsItAndItLiesOverTheBookAgainWhichHasTheWholeScreen() {
        show()
        val whole = page().fetchSemanticsNode().boundsInRoot
        tap(BookTags.CONTENTS)
        val lying = compose.onNodeWithTag(BookTags.PANEL_OVER).fetchSemanticsNode().boundsInRoot
        tap(BookTags.PANEL_PIN)
        val standing = compose.onNodeWithTag(BookTags.PANEL_PINNED).fetchSemanticsNode().boundsInRoot
        assertEquals("pinned, the panel is where it lay: only the book moved", lying, standing)

        tap(BookTags.PANEL_PIN)

        assertFalse(pinned())
        assertEquals(whole, page().fetchSemanticsNode().boundsInRoot)
        compose.onNodeWithTag(BookTags.PANEL_OVER).assertIsDisplayed()
        val over = compose.onNodeWithTag(BookTags.PANEL_OVER).fetchSemanticsNode().boundsInRoot
        assertEquals("unpinned it has not gone: it lies over the book", lying, over)
        val dimmed = compose.onAllNodesWithTag(BookTags.PANEL_SCRIM).fetchSemanticsNodes()
        assertTrue("and the book is dimmed behind it again", dimmed.isNotEmpty())
    }

    @Test
    fun theCrossAndTheListButtonPutAPinnedPanelAwayAndItComesBackPinned() {
        show()
        val whole = page().fetchSemanticsNode().boundsInRoot
        tap(BookTags.CONTENTS)
        tap(BookTags.PANEL_PIN)
        tap(BookTags.PANEL_CLOSE)
        assertFalse("the cross puts it away", pinned())
        assertEquals("and the book has the whole screen", whole, page().fetchSemanticsNode().boundsInRoot)

        tap(BookTags.CONTENTS)
        assertTrue("opened again, it is still pinned beside the book", pinned())

        tap(BookTags.CONTENTS)
        assertFalse("the button that opens the panel puts a pinned one away", pinned())
        tap(BookTags.CONTENTS)
        assertTrue("and brings it back pinned", pinned())
    }

    @Test
    fun aPanelIsOutOrAwayAndPinnedOrNotAndPinningLeavesItOut() {
        val side = SidePanel()
        assertFalse(side.now().out || side.now().pinned)

        side.asked()
        assertTrue("the button brings it out over the book", side.now().over)
        side.asked()
        assertTrue("and brings out nothing more while it lies there", side.now().over)

        side.togglePin()
        assertTrue("pinned it is still out, beside the book", side.now().beside)
        side.passed()
        assertTrue("a place chosen in it does not put a pinned panel away", side.now().beside)

        side.asked()
        assertTrue("the button puts a pinned panel away but leaves it pinned", side.pinned)
        assertFalse(side.now().beside)
        side.asked()
        assertTrue("and brings it back beside the book", side.now().beside)

        side.shut()
        assertTrue("its cross puts it away, still pinned", side.pinned && !side.out)
        side.asked()
        side.togglePin()
        assertTrue("unpinned it stays out, over the book", side.now().over)
        side.passed()
        assertFalse("where a place chosen in it puts it away", side.out)
    }

    @Test
    fun onShowForTheSettingsThePanelStandsOutBesideTheBookWhateverItWasLeftAs() {
        val side = SidePanel()

        assertTrue(side.now(onShow = true).beside)
        assertFalse("and is as it was once it is no longer on show", side.now().out)
    }

}
