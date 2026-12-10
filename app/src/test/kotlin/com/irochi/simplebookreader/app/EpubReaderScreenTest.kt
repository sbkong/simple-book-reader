package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubSession
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.MarkStamp
import com.irochi.simplebookreader.app.epub.NotesRequest
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Snippet
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class EpubReaderScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val places = InMemoryEpubLocations()
    private val typography = InMemoryTypography()
    private val bookmarks = InMemoryBookmarks()
    private val book = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 1L)
    private val found = EpubLocation("{\"href\":\"c5.xhtml\"}", 0.62f)
    private val session = FakeEpubSession(
        contents = listOf(TocEntry("Chapter 1", 0, "c1.xhtml"), TocEntry("Chapter 2", 0, "c2.xhtml")),
        hits = listOf(SearchHit(found, TextRange(16, 3), Snippet("The quick brown fox", TextRange(16, 3)))),
    )
    private val halfway = EpubLocation("{\"href\":\"c4.xhtml\"}", 0.5f)
    private val openedFrom = mutableListOf<EpubLocation?>()
    private var closes = 0

    private val highlights = InMemoryEpubHighlights()
    private val marks = EpubMarksViewModel(book.id, highlights, MarkStamp(newId = { "new" }, now = { 9L }))
    private val asked = mutableListOf<NotesRequest>()

    private fun tools(open: suspend (Book, EpubLocation?) -> EpubSession?) = EpubTools(open, marks) { asked += it }

    private fun show(inLibrary: Boolean = true, readable: Boolean = true) {
        if (inLibrary) runBlocking { library.add(book) }
        val viewModel = EpubReaderViewModel(book.id, EpubStorage(library, places, typography, bookmarks))
        val open: suspend (Book, EpubLocation?) -> EpubSession? = { _, from ->
            openedFrom += from
            session.takeIf { readable }
        }
        compose.setContent { EpubReaderScreen(viewModel, tools(open), onClose = { closes++ }) }
        compose.waitForIdle()
    }

    @Test
    fun untilThePagesHaveTheirTextOnScreenASignSaysTheyAreComing() {
        show()
        compose.onNodeWithTag(EpubTags.LOADING).assertIsDisplayed()

        session.moves.tryEmit(EpubLocation("c1.xhtml", 0.1f))
        compose.waitForIdle()

        compose.onNodeWithTag(EpubTags.LOADING).assertDoesNotExist()
    }

    private fun menuShows(option: Int) =
        compose.onAllNodes(hasText(context.getString(option))).fetchSemanticsNodes().isNotEmpty()

    /** Opens the text menu unless it is still open, and picks from it. */
    private fun chooseText(option: Int) {
        if (!menuShows(option)) compose.onNodeWithTag(EpubTags.TEXT_OPTIONS).performClick()
        compose.onNodeWithText(context.getString(option)).performClick()
        compose.waitForIdle()
    }

    @Test
    fun theTextMenuStaysOpenWhileTheSizeIsChangedAndClosesOnAnyOtherChoice() {
        show()

        chooseText(R.string.epub_text_larger)
        assertTrue("open for the next step", menuShows(R.string.epub_text_smaller))
        chooseText(R.string.epub_text_larger)
        assertEquals("two steps up", 120, typography.current.value.fontSizePercent)

        chooseText(R.string.epub_font_serif)
        assertFalse(menuShows(R.string.epub_text_smaller))
    }

    @Test
    fun aBookOpensWithItsTitleFromThePlaceItWasLeftUsingTheSharedTextSetting() {
        val left = EpubLocation("{\"href\":\"c3.xhtml\"}", 0.37f)
        places.places[book.id] = left
        typography.current.value = EpubTypography(140, EpubFont.SERIF, LineSpacing.WIDE)
        show()

        compose.onNodeWithText("A Novel").assertIsDisplayed()
        compose.onNodeWithTag(EpubTags.PROGRESS).assertTextEquals("37%")
        assertEquals(listOf<EpubLocation?>(left), openedFrom)
        assertTrue(session.showing)
        assertEquals(EpubTypography(140, EpubFont.SERIF, LineSpacing.WIDE), session.shownWith)
    }

    @Test
    fun turningPagesUpdatesTheProgressAndRemembersThePlace() {
        show()
        compose.onNodeWithTag(EpubTags.PROGRESS).assertTextEquals("0%")

        val moved = EpubLocation("{\"href\":\"c5.xhtml\"}", 0.62f)
        session.moves.tryEmit(moved)
        compose.waitForIdle()

        compose.onNodeWithTag(EpubTags.PROGRESS).assertTextEquals("62%")
        assertEquals(moved, places.places[book.id])
    }

    @Test
    fun textChoicesReachTheBookOnScreenAndAreKept() {
        show()

        chooseText(R.string.epub_text_larger)
        chooseText(R.string.epub_font_serif)
        chooseText(R.string.epub_spacing_wide)

        val chosen = EpubTypography(110, EpubFont.SERIF, LineSpacing.WIDE)
        assertEquals(chosen, typography.current.value)
        assertEquals(chosen, session.applied.last())
    }

    @Test
    fun theContentsListTheBooksChaptersAndChoosingOneGoesThere() {
        show()

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText("Chapter 2").performClick()
        compose.waitForIdle()

        assertEquals(listOf("c2.xhtml"), session.wentTo)
    }

    @Test
    fun aTapInTheMiddleOfThePagePutsTheBarAwayAndAnotherBringsItBack() {
        show()
        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()

        session.middle.tryEmit(Unit)
        compose.waitForIdle()
        compose.onNodeWithTag(BookTags.CONTENTS).assertDoesNotExist()
        compose.onNodeWithTag(EpubTags.PROGRESS).assertDoesNotExist()

        session.middle.tryEmit(Unit)
        compose.waitForIdle()
        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()
        compose.onNodeWithTag(EpubTags.PROGRESS).assertIsDisplayed()
    }

    @Test
    fun theChapterBeingReadIsMarkedInTheContents() {
        places.places[book.id] = EpubLocation("{\"href\":\"c2.xhtml\"}", 0.6f)
        show()

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()

        compose.onNodeWithText("Chapter 2").assertIsSelected()
        compose.onNodeWithText("Chapter 1").assertIsNotSelected()
    }

    @Test
    fun aBookmarkedPlaceIsListedByItsProgressAndChoosingItReturnsThere() {
        runBlocking { bookmarks.add(Bookmark(book.id, BookmarkPlace.Epub(halfway), 1L)) }
        show()

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_bookmarks)).performClick()
        compose.onNodeWithText("50%").performClick()
        compose.waitForIdle()

        assertEquals(listOf(halfway), session.returnedTo)
    }

    @Test
    fun aBookmarkSaysWhichChapterItIsInWhenTheContentsNameIt() {
        val inChapterTwo = EpubLocation("{\"href\":\"c2.xhtml\"}", 0.7f)
        val elsewhere = EpubLocation("{\"href\":\"notes.xhtml\"}", 0.9f)
        runBlocking {
            bookmarks.add(Bookmark(book.id, BookmarkPlace.Epub(inChapterTwo), 1L))
            bookmarks.add(Bookmark(book.id, BookmarkPlace.Epub(elsewhere), 2L))
        }
        show()

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_bookmarks)).performClick()

        compose.onNodeWithText("Chapter 2").assertIsDisplayed()
        compose.onNodeWithText("70%").assertIsDisplayed()
        compose.onNodeWithText("90%").assertIsDisplayed()
        compose.onNodeWithText("Chapter 1").assertDoesNotExist()
    }

    @Test
    fun aBookmarkCanBeDeletedFromTheList() {
        runBlocking { bookmarks.add(Bookmark(book.id, BookmarkPlace.Epub(halfway), 1L)) }
        show()

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_bookmarks)).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.bookmark_remove_from_list)).performClick()
        compose.waitForIdle()

        assertEquals(emptyList<Bookmark>(), bookmarks.all.value)
        compose.onNodeWithText(context.getString(R.string.bookmarks_empty)).assertIsDisplayed()
    }

    @Test
    fun theBookmarkButtonMarksThePlaceBeingRead() {
        show()
        session.moves.tryEmit(halfway)
        compose.waitForIdle()

        compose.onNodeWithTag(BookTags.BOOKMARK).performClick()
        compose.waitForIdle()

        assertEquals(listOf(BookmarkPlace.Epub(halfway)), bookmarks.all.value.map { it.place })
    }

    @Test
    fun searchingListsMatchesByProgressAndChoosingOneShowsItMarked() {
        show()

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_search)).performClick()
        compose.onNodeWithTag(BookTags.SEARCH_FIELD).performTextInput("fox")
        compose.onNodeWithContentDescription(context.getString(R.string.search_go)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("62%").assertIsDisplayed()
        compose.onNodeWithText("The quick brown fox").performClick()
        compose.waitForIdle()

        assertEquals(listOf(found), session.shownFound)
    }

    @Test
    fun aMatchChosenInAnEpubCanBeSteppedFromAndBeingDoneTakesItsMarkOff() {
        show()
        compose.onNodeWithTag(BookTags.FOUND_BAR).assertDoesNotExist()
        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_search)).performClick()
        compose.onNodeWithTag(BookTags.SEARCH_FIELD).performTextInput("fox")
        compose.onNodeWithContentDescription(context.getString(R.string.search_go)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText("The quick brown fox").performClick()
        compose.waitForIdle()

        compose.onNodeWithText(context.getString(R.string.search_found_of, 1, 1)).assertIsDisplayed()
        compose.onNodeWithTag(BookTags.FOUND_NEXT).assertIsNotEnabled()

        compose.onNodeWithTag(BookTags.FOUND_CLOSE).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(BookTags.FOUND_BAR).assertDoesNotExist()
        assertEquals(1, session.foundCleared)
    }

    @Test
    fun theBarAlongTheBottomShowsHowFarTheReaderIsAndGoesWhereItIsDraggedTo() {
        show()
        session.moves.tryEmit(halfway)
        compose.waitForIdle()
        val slider = compose.onNodeWithTag(BookTags.PROGRESS_SLIDER)
        slider.assertIsDisplayed()
        assertEquals(0.5f, slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current, NEAR)

        slider.performSemanticsAction(SemanticsActions.SetProgress) { check(it(0.8f)) }
        compose.waitForIdle()

        assertEquals(listOf(0.8f), session.wentToProgress)
    }

    @Test
    fun theBarAlongTheBottomGoesAwayAndComesBackWithTheOthers() {
        show()
        compose.onNodeWithTag(BookTags.PROGRESS_SLIDER).assertIsDisplayed()

        session.middle.tryEmit(Unit)
        compose.waitForIdle()
        compose.onNodeWithTag(BookTags.PROGRESS_SLIDER).assertDoesNotExist()

        session.middle.tryEmit(Unit)
        compose.waitForIdle()
        compose.onNodeWithTag(BookTags.PROGRESS_SLIDER).assertIsDisplayed()
        compose.onNodeWithTag(EpubTags.PROGRESS).assertIsDisplayed()
    }

    @Test
    fun aBookThatCannotBeOpenedSaysSo() {
        show(readable = false)

        compose.onNodeWithText(context.getString(R.string.epub_cannot_open)).assertIsDisplayed()
    }

    @Test
    fun aBookThatIsGoneSaysSo() {
        show(inLibrary = false)

        compose.onNodeWithText(context.getString(R.string.reader_missing)).assertIsDisplayed()
    }

    @Test
    fun aBookClosedAndOpenedAgainStartsFromWhereItWasLeft() {
        runBlocking { library.add(book) }
        var open by mutableStateOf(true)
        val viewModel = EpubReaderViewModel(book.id, EpubStorage(library, places, typography, bookmarks))
        compose.setContent {
            if (open) {
                val opening: suspend (Book, EpubLocation?) -> EpubSession? = { _, from ->
                    openedFrom += from
                    session
                }
                EpubReaderScreen(viewModel, tools(opening), onClose = {})
            }
        }
        compose.waitForIdle()
        session.moves.tryEmit(halfway)
        compose.waitForIdle()
        compose.onNodeWithTag(EpubTags.PROGRESS).assertTextEquals("50%")

        open = false
        compose.waitForIdle()
        open = true
        compose.waitForIdle()

        assertEquals(listOf(null, halfway), openedFrom)
        compose.onNodeWithTag(EpubTags.PROGRESS).assertTextEquals("50%")
    }

    @Test
    fun leavingTheBookTakesItOffTheScreenAndClosesIt() {
        runBlocking { library.add(book) }
        var open by mutableStateOf(true)
        val viewModel = EpubReaderViewModel(book.id, EpubStorage(library, places, typography, bookmarks))
        compose.setContent {
            if (open) EpubReaderScreen(viewModel, tools { _, _ -> session }, onClose = { closes++ })
        }
        compose.waitForIdle()
        assertTrue(session.showing)

        compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
        assertEquals(1, closes)
        open = false
        compose.waitForIdle()

        assertFalse(session.showing)
        assertTrue(session.closed)
    }

    private companion object {
        const val NEAR = 0.01f
    }
}
