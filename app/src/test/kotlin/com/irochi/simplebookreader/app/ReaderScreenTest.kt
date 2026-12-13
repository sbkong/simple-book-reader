package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.MOST_MATCHES
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ScreenShape
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Snippet
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.domain.reading.ViewMode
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

@RunWith(RobolectricTestRunner::class)
class ReaderScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val positions = InMemoryReadingPositions()
    private val layouts = InMemoryReadingLayouts()
    private val bookmarks = InMemoryBookmarks()
    private val storage get() = ReaderStorage(library, positions, layouts, bookmarks)
    private val tenPages = Book(BookId("b10"), "Ten", BookFormat.PDF, PageCount(10), 2L)
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private var closes = 0

    private fun show(pages: FakePages = FakePages(), of: Book = book, inLibrary: Boolean = true) {
        if (inLibrary) runBlocking { library.add(of) }
        val viewModel = ReaderViewModel(of.id, storage)
        compose.setContent { ReaderScreen(viewModel, toolsFor(pages), onClose = { closes++ }) }
    }

    private val journal = InMemoryJournal()
    private val exported = mutableListOf<ExportRequest>()
    private var desk: AnnotationDesk? = null
    private val pens = InMemoryPens()

    /** The desk is made the way the app makes it, but with a journal the test can read. */
    private fun toolsFor(pages: FakePages) = ReaderTools(
        openPages = { pages },
        onExport = { exported += it },
        deskFor = { book, file ->
            AnnotationDesk(book.id, journal, file, CoroutineScope(Dispatchers.Unconfined), pens).also { desk = it }
        },
    )

    private fun waiting(): List<PageAnnotation> = checkNotNull(desk).state.value.drafts.pending

    /** Takes the tool in hand. Annotating begins with the pen, and choosing the tool in hand would put it down. */
    private fun pick(tool: Tool) {
        val chip = compose.onNodeWithTag(AnnotateTags.tool(tool))
        val inHand = chip.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Selected) { false }
        if (!inHand) chip.performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun indicator() = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR)

    private fun page() = compose.onNodeWithTag(ReaderTags.PAGE)

    @Test
    fun aBookOpensWithItsTitleOnThePageWhereReadingStopped() {
        positions.pages[book.id] = PageIndex(1)
        show()

        compose.onNodeWithText("Deep Learning").assertIsDisplayed()
        indicator().assertTextEquals("2 / 3")
    }

    @Test
    fun swipingTurnsPagesLikeABook() {
        show()

        page().performTouchInput { swipeLeft() }
        indicator().assertTextEquals("2 / 3")
        page().performTouchInput { swipeRight() }
        indicator().assertTextEquals("1 / 3")
        assertEquals(PageIndex(0), positions.pages[book.id])
    }

    @Test
    fun tappingTheSidesTurnsPagesAndTheMiddleDoesNot() {
        show()

        page().performTouchInput { click(Offset(width * 0.9f, height / 2f)) }
        indicator().assertTextEquals("2 / 3")
        // The middle puts the bars away and brings them back; the page stays.
        page().performTouchInput { click(Offset(width / 2f, height / 2f)) }
        page().performTouchInput { click(Offset(width / 2f, height / 2f)) }
        indicator().assertTextEquals("2 / 3")
        page().performTouchInput { click(Offset(width * 0.1f, height / 2f)) }
        indicator().assertTextEquals("1 / 3")
    }

    private fun choose(option: Int) {
        compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
        compose.onNodeWithText(context.getString(option)).performClick()
    }

    private fun leftEdgeOf(pageNumber: Int): Float =
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex.ofPageNumber(pageNumber)))
            .fetchSemanticsNode().boundsInRoot.left

    @Test
    fun choosingTwoPagesShowsFacingPagesWithTheCoverAlone() {
        show(of = tenPages)

        choose(R.string.view_spread)
        indicator().assertTextEquals("1 / 10")
        page().performTouchInput { swipeLeft() }

        indicator().assertTextEquals("2-3 / 10")
        assertTrue("page 2 is left of page 3", leftEdgeOf(2) < leftEdgeOf(3))
        assertEquals(ViewMode.Spread(coverAlone = true), layouts.layouts[tenPages.id]?.mode)
    }

    @Test
    fun theCoverCanJoinTheFirstSpread() {
        show(of = tenPages)

        choose(R.string.view_spread)
        choose(R.string.view_cover_alone)

        indicator().assertTextEquals("1-2 / 10")
    }

    @Test
    fun twoPagesCanAdvanceOnePageAtATime() {
        show(of = tenPages)

        choose(R.string.view_sliding)
        indicator().assertTextEquals("1-2 / 10")
        page().performTouchInput { swipeLeft() }

        indicator().assertTextEquals("2-3 / 10")
    }

    @Test
    fun continuousScrollShowsThePagesInOneColumnAndThePageAtTheTopIsTheOneBeingRead() {
        show(of = tenPages)

        choose(R.string.view_continuous)
        indicator().assertTextEquals("1 / 10")
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).assertIsDisplayed()

        page().performScrollToIndex(4)
        compose.waitForIdle()

        indicator().assertTextEquals("5 / 10")
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(4))).assertIsDisplayed()
        assertEquals(PageIndex(4), positions.pages[tenPages.id])
        assertEquals(ViewMode.Continuous, layouts.layouts[tenPages.id]?.mode)
    }

    @Test
    fun aBookLeftInContinuousScrollReopensAtItsPageAndEveryPageIsAsWideAsTheScreen() {
        layouts.layouts[tenPages.id] = ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT)
        positions.pages[tenPages.id] = PageIndex(6)
        val pages = FakePages()
        show(pages, of = tenPages)
        compose.waitForIdle()

        indicator().assertTextEquals("7 / 10")
        val shown = compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(6))).fetchSemanticsNode().boundsInRoot
        val screen = page().fetchSemanticsNode().boundsInRoot
        assertEquals(screen.width, shown.width, 1f)
        assertEquals(shown.top, screen.top, 1f)
    }

    @Test
    fun inContinuousScrollAPageChosenElsewhereIsScrolledToAndAToolHoldsTheColumnStill() {
        layouts.layouts[tenPages.id] = ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT)
        show(of = tenPages)
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.PEN)

        compose.onNodeWithContentDescription(context.getString(R.string.annotate_next_page))
            .performScrollTo()
            .performClick()
        compose.waitForIdle()
        indicator().assertTextEquals("2 / 10")
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(1))).assertIsDisplayed()

        page().performTouchInput { swipeUp() }
        compose.waitForIdle()

        indicator().assertTextEquals("2 / 10")
        assertEquals(PageIndex(1), waiting().single().page)
    }

    @Test
    fun theBarAtTheBottomGoesStraightToAPageAndFollowsThePageBeingRead() {
        show(of = tenPages)
        val slider = compose.onNodeWithTag(ReaderTags.PAGE_SLIDER)

        slider.performSemanticsAction(SemanticsActions.SetProgress) { check(it(6f)) }
        compose.waitForIdle()
        indicator().assertTextEquals("7 / 10")
        assertEquals(PageIndex(6), positions.pages[tenPages.id])

        page().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        val shown = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(7f, shown.current, 0.01f)
        assertEquals(0f..9f, shown.range)
    }

    @Test
    fun aOnePageBookHasNoBarAtTheBottom() {
        val leaflet = Book(BookId("b0"), "Leaflet", BookFormat.PDF, PageCount(1), 3L)
        show(of = leaflet)
        compose.waitForIdle()

        indicator().assertTextEquals("1 / 1")
        compose.onNodeWithTag(ReaderTags.PAGE_SLIDER).assertDoesNotExist()
    }

    @Test
    fun aBookNeverOpenedStartsInTheLayoutThatSuitsTheScreen() {
        runBlocking { library.add(tenPages) }
        val openBook = ReadingLayout.startingOn(ScreenShape(1280, 800))
        val wide = ReaderStorage(library, positions, layouts, bookmarks, openBook)
        val viewModel = ReaderViewModel(tenPages.id, wide)
        compose.setContent { ReaderScreen(viewModel, toolsFor(FakePages()), onClose = {}) }
        compose.waitForIdle()
        page().performTouchInput { swipeLeft() }

        indicator().assertTextEquals("2-3 / 10")
    }

    @Test
    fun inARightToLeftBookTheGesturesAndThePagesAreMirrored() {
        layouts.layouts[tenPages.id] = ReadingLayout(ViewMode.SlidingSpread, PageTurnDirection.LEFT_TO_RIGHT)
        show(of = tenPages)

        choose(R.string.view_right_to_left)
        page().performTouchInput { swipeRight() }
        indicator().assertTextEquals("2-3 / 10")
        assertTrue("page 3 is left of page 2", leftEdgeOf(3) < leftEdgeOf(2))

        page().performTouchInput { click(Offset(width * 0.1f, height / 2f)) }
        indicator().assertTextEquals("3-4 / 10")
        page().performTouchInput { swipeLeft() }
        indicator().assertTextEquals("2-3 / 10")
    }

    @Test
    fun croppingMarginsIsOffUntilChosenAndThenRemembered() {
        val pages = FakePages()
        show(pages, of = tenPages)
        compose.waitForIdle()
        assertEquals(false, pages.lastCropped)

        choose(R.string.view_crop_margins)
        compose.waitForIdle()

        assertEquals(true, pages.lastCropped)
        assertEquals(true, layouts.layouts[tenPages.id]?.cropMargins)
    }

    private companion object {
        const val SETTLE_MILLIS = 1_000L
    }

    private fun zoomPercent(): String =
        page().fetchSemanticsNode().config[SemanticsProperties.StateDescription]

    private fun pinchOpen() = page().performTouchInput {
        pinch(
            start0 = Offset(centerX - 20f, centerY),
            end0 = Offset(centerX - 120f, centerY),
            start1 = Offset(centerX + 20f, centerY),
            end1 = Offset(centerX + 120f, centerY),
        )
    }

    @Test
    fun spreadingTwoFingersEnlargesThePageAndItIsRedrawnSharper() {
        val pages = FakePages()
        show(pages)
        compose.waitForIdle()
        assertEquals("100%", zoomPercent())
        val fitted = pages.boxes.last()

        pinchOpen()
        // Pages are redrawn finer a moment after the fingers settle.
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        compose.waitForIdle()

        assertTrue("zoomed in: ${zoomPercent()}", zoomPercent().removeSuffix("%").toInt() > 150)
        assertTrue("redrawn larger than $fitted: ${pages.boxes.last()}", pages.boxes.last().width > fitted.width)
    }

    @Test
    fun aZoomedPageIsDraggedBySwipesAndTurnedByTappingTheSide() {
        show()
        pinchOpen()
        compose.waitForIdle()

        page().performTouchInput { swipeLeft() }
        indicator().assertTextEquals("1 / 3")

        page().performTouchInput { click(Offset(width * 0.9f, height / 2f)) }
        indicator().assertTextEquals("2 / 3")
        compose.waitForIdle()
        assertEquals("the next page starts unzoomed", "100%", zoomPercent())
    }

    @Test
    fun fittingTheWidthEnlargesANarrowPageToFillTheScreenAcross() {
        show(FakePages(widthShare = 0.5f), of = tenPages)
        compose.waitForIdle()
        assertEquals("100%", zoomPercent())

        choose(R.string.view_fit_width)
        compose.waitForIdle()

        assertEquals("200%", zoomPercent())
        assertEquals(PageFit.WIDTH, layouts.layouts[tenPages.id]?.fit)

        page().performTouchInput { swipeLeft() }
        indicator().assertTextEquals("2 / 10")
        compose.waitForIdle()
        assertEquals("the next page is fitted to the width too", "200%", zoomPercent())

        choose(R.string.view_fit_page)
        compose.waitForIdle()
        assertEquals("100%", zoomPercent())
    }

    private val chapters = listOf(
        TocEntry("Chapter 1", 0, PageIndex.ofPageNumber(1)),
        TocEntry("Section 1.1", 1, PageIndex.ofPageNumber(2)),
        TocEntry("Chapter 2", 0, PageIndex.ofPageNumber(6)),
        TocEntry("", 0, null),
    )

    @Test
    fun theContentsListTheBooksChaptersAndChoosingOneGoesThere() {
        show(FakePages(contents = chapters), of = tenPages)

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText("Section 1.1").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.contents_untitled)).assertIsDisplayed()
        compose.onNodeWithText("Chapter 2").performClick()
        compose.waitForIdle()

        indicator().assertTextEquals("6 / 10")
        assertEquals(PageIndex.ofPageNumber(6), positions.pages[tenPages.id])
    }

    @Test
    fun theChapterBeingReadIsMarkedInTheContents() {
        positions.pages[tenPages.id] = PageIndex.ofPageNumber(4)
        show(FakePages(contents = chapters), of = tenPages)

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()

        compose.onNodeWithText("Section 1.1").assertIsSelected()
        compose.onNodeWithText("Chapter 2").assertIsNotSelected()
    }

    @Test
    fun aBookWithoutContentsSaysSo() {
        show(of = tenPages)

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()

        compose.onNodeWithText(context.getString(R.string.contents_empty)).assertIsDisplayed()
    }

    private fun bookmarkButton() = compose.onNodeWithTag(BookTags.BOOKMARK)

    private fun openBookmarkList() {
        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_bookmarks)).performClick()
        compose.waitForIdle()
    }

    @Test
    fun theBookmarkButtonMarksThePageAndShowsThatItIsMarked() {
        show(of = tenPages)
        bookmarkButton().assertContentDescriptionEquals(context.getString(R.string.bookmark_add))

        bookmarkButton().performClick()
        compose.waitForIdle()

        bookmarkButton().assertContentDescriptionEquals(context.getString(R.string.bookmark_remove))
        assertEquals(listOf(BookmarkPlace.Page(PageIndex(0))), bookmarks.all.value.map { it.place })

        page().performTouchInput { swipeLeft() }
        bookmarkButton().assertContentDescriptionEquals(context.getString(R.string.bookmark_add))
    }

    @Test
    fun theBookmarkListGoesToAPageAndRemovesBookmarks() {
        runBlocking {
            bookmarks.add(Bookmark(tenPages.id, BookmarkPlace.Page(PageIndex.ofPageNumber(7)), 1L))
            bookmarks.add(Bookmark(tenPages.id, BookmarkPlace.Page(PageIndex.ofPageNumber(3)), 2L))
        }
        show(of = tenPages)

        openBookmarkList()
        compose.onNodeWithText(context.getString(R.string.book_page, 3)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.book_page, 7)).performClick()
        compose.waitForIdle()
        indicator().assertTextEquals("7 / 10")

        openBookmarkList()
        val delete = context.getString(R.string.bookmark_remove_from_list)
        compose.onAllNodesWithContentDescription(delete)[0].performClick()
        compose.waitForIdle()
        assertEquals(listOf(BookmarkPlace.Page(PageIndex.ofPageNumber(7))), bookmarks.all.value.map { it.place })
    }

    @Test
    fun aBookWithoutBookmarksSaysSo() {
        show(of = tenPages)

        openBookmarkList()

        compose.onNodeWithText(context.getString(R.string.bookmarks_empty)).assertIsDisplayed()
    }

    private val foxes = listOf(
        SearchHit(PageIndex.ofPageNumber(2), TextRange(16, 3), Snippet("The quick brown fox jumps", TextRange(16, 3))),
        SearchHit(PageIndex.ofPageNumber(7), TextRange(9, 3), Snippet("A second Fox appears", TextRange(9, 3))),
    )

    private fun searchFor(words: String) {
        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_search)).performClick()
        compose.onNodeWithTag(BookTags.SEARCH_FIELD).performTextInput(words)
        compose.onNodeWithContentDescription(context.getString(R.string.search_go)).performClick()
        compose.waitForIdle()
    }

    @Test
    fun aSearchThatStoppedAtTheMostItShowsSaysSoAndAShorterOneDoesNot() {
        val cut = context.getString(R.string.search_cut_short, MOST_MATCHES)
        val many = List(MOST_MATCHES) { foxes.first() }
        show(FakePages(hits = many), of = tenPages)

        searchFor("fox")

        compose.onNodeWithText(cut).assertIsDisplayed()
    }

    @Test
    fun aSearchThatReachedTheEndOfTheBookSaysNothingAboutStopping() {
        show(FakePages(hits = foxes), of = tenPages)

        searchFor("fox")

        compose.onNodeWithText("The quick brown fox jumps").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.search_cut_short, MOST_MATCHES)).assertDoesNotExist()
    }

    @Test
    fun searchingListsEveryMatchWithItsPageAndChoosingOneGoesThereAndHighlightsIt() {
        val pages = FakePages(hits = foxes)
        show(pages, of = tenPages)

        searchFor("fox")
        compose.onNodeWithText("The quick brown fox jumps").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.book_page, 2)).assertIsDisplayed()
        compose.onNodeWithText("A second Fox appears").performClick()
        compose.waitForIdle()

        indicator().assertTextEquals("7 / 10")
        assertEquals(TextRange(9, 3), pages.highlights[PageIndex.ofPageNumber(7)])
    }

    @Test
    fun onlyThePageOfTheChosenMatchIsHighlighted() {
        val pages = FakePages(hits = foxes)
        show(pages, of = tenPages)
        searchFor("fox")
        compose.onNodeWithText("A second Fox appears").performClick()
        compose.waitForIdle()

        page().performTouchInput { swipeLeft() }
        compose.waitForIdle()

        indicator().assertTextEquals("8 / 10")
        assertEquals(null, pages.highlights[PageIndex.ofPageNumber(8)])
    }

    @Test
    fun aSearchThatFindsNothingSaysSo() {
        show(FakePages(hits = foxes), of = tenPages)

        searchFor("wolf")

        compose.onNodeWithText(context.getString(R.string.search_none)).assertIsDisplayed()
    }

    @Test
    fun thePagePreviewsShowSmallPagesAndChoosingOneGoesThere() {
        positions.pages[tenPages.id] = PageIndex.ofPageNumber(2)
        show(of = tenPages)

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_pages_tab)).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(BookTags.pagePreview(PageIndex.ofPageNumber(2))).assertIsSelected()
        compose.onNodeWithTag(BookTags.pagePreview(PageIndex.ofPageNumber(1))).assertIsNotSelected()
        compose.onNodeWithTag(BookTags.pagePreview(PageIndex.ofPageNumber(3))).performClick()
        compose.waitForIdle()

        indicator().assertTextEquals("3 / 10")
    }

    @Test
    fun thePenDrawsALineWhereTheFingerGoesAndItStaysTheReadersWhenDone() {
        val pages = FakePages()
        show(pages, of = tenPages)

        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.PEN)
        drawOnFirstPage(0.2f, 0.5f, 0.8f, 0.5f)
        compose.waitForIdle()

        val line = (waiting().single() as PageAnnotation.Ink).stroke
        assertEquals(PageIndex(0), waiting().single().page)
        assertEquals(0.2f, line.points.first().x, 0.03f)
        assertEquals(0.8f, line.points.last().x, 0.03f)
        assertEquals(0.5f, line.points.last().y, 0.03f)
        indicator().assertTextEquals("1 / 10")

        // The toolbar is wider than this small test screen, so the button is scrolled to first.
        compose.onNodeWithTag(AnnotateTags.DONE).performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("nothing is written into the book's file", 0, pages.annotations.inFile.size)
        assertEquals(1, waiting().size)
        assertEquals(1, journal.kept[tenPages.id]?.size)
    }

    @Test
    fun aTouchLandsOnTheRightSpotOfThePageWhenOnlyPartOfThePageIsShown() {
        val pages = FakePages().apply { part = ContentBounds(0.2f, 0.2f, 0.8f, 0.8f) }
        show(pages, of = tenPages)
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.PEN)

        drawOnFirstPage(0.5f, 0.5f, 1f, 0.5f)
        compose.waitForIdle()

        val line = (waiting().single() as PageAnnotation.Ink).stroke
        assertEquals("the middle of the picture is the middle of the page", 0.5f, line.points.first().x, 0.03f)
        assertEquals("the edge of the picture is the edge of the part shown", 0.8f, line.points.last().x, 0.03f)
    }

    @Test
    fun undoTakesBackAStrokeAndTheEraserRemovesOne() {
        show(of = tenPages)
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.PEN)
        // In the middle of the page, clear of the tool box and the buttons that float over its top.
        drawOnFirstPage(0.2f, 0.45f, 0.8f, 0.45f)
        drawOnFirstPage(0.2f, 0.6f, 0.8f, 0.6f)
        compose.waitForIdle()
        assertEquals(2, waiting().size)

        compose.onNodeWithTag(AnnotateTags.UNDO).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(1, waiting().size)

        pick(Tool.ERASER)
        drawOnFirstPage(0.5f, 0.4f, 0.5f, 0.5f)
        compose.waitForIdle()
        assertEquals(0, waiting().size)
    }

    @Test
    fun draggingTheTextHighlighterMarksTheTextUnderIt() {
        val marked = listOf(ContentBounds(0.1f, 0.1f, 0.6f, 0.13f))
        val pages = FakePages().apply { textBoxes = marked }
        show(pages, of = tenPages)
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.TEXT_HIGHLIGHTER)

        drawOnFirstPage(0.1f, 0.5f, 0.6f, 0.5f)
        compose.waitForIdle()

        assertEquals(marked, (waiting().single() as PageAnnotation.Highlight).boxes)
    }

    @Test
    fun aNoteIsPinnedWhereTheReaderTapsWithTheTextTheyType() {
        show(of = tenPages)
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.NOTE)

        firstPage().performTouchInput { click(Offset(width * 0.7f, height * 0.3f)) }
        compose.onNodeWithTag(AnnotateTags.NOTE_FIELD).performTextInput("다시 볼 것")
        compose.onNodeWithText(context.getString(R.string.note_save)).performClick()
        compose.waitForIdle()

        val note = waiting().single() as PageAnnotation.Note
        assertEquals("다시 볼 것", note.text)
        assertEquals(0.7f, note.at.x, 0.03f)
        assertEquals(0.3f, note.at.y, 0.03f)
    }

    @Test
    fun whileAToolIsInHandSwipingDrawsInsteadOfTurningThePage() {
        show(of = tenPages)
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.HIGHLIGHTER)

        page().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        indicator().assertTextEquals("1 / 10")
        assertEquals(PenKind.HIGHLIGHTER, (waiting().single() as PageAnnotation.Ink).stroke.kind)

        compose.onNodeWithContentDescription(context.getString(R.string.annotate_next_page))
            .performScrollTo()
            .performClick()
        indicator().assertTextEquals("2 / 10")
    }

    @Test
    fun theAnnotationListShowsWhatIsInTheBookGoesToItsPageAndDeletesIt() {
        val pages = FakePages()
        pages.annotations.inFile += PageAnnotation.Note(PageIndex.ofPageNumber(6), PagePoint(0.5f, 0.5f), "다시 볼 것")
        show(pages, of = tenPages)

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(context.getString(R.string.book_annotations)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("다시 볼 것", substring = true).assertIsDisplayed().performClick()
        compose.waitForIdle()
        indicator().assertTextEquals("6 / 10")

        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithContentDescription(context.getString(R.string.annotation_delete)).performClick()
        compose.waitForIdle()
        assertEquals(0, pages.annotations.shown.size)
        assertEquals("the file still holds it", 1, pages.annotations.inFile.size)
        compose.onNodeWithText(context.getString(R.string.annotations_empty)).assertIsDisplayed()
    }

    @Test
    fun exportingAsksForACopyOfTheBookAndSaysWhetherTheBookIsSigned() {
        val pages = FakePages()
        show(pages, of = tenPages)

        compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
        compose.onNodeWithText(context.getString(R.string.export_annotated)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf(tenPages), exported.map { it.book })
        assertFalse(exported.single().signed)

        pages.isSigned = true
        compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
        compose.onNodeWithText(context.getString(R.string.export_annotated)).performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(exported.last().signed)
    }

    @Test
    fun anExportWaitsUntilEverythingDrawnIsWrittenDown() {
        show(of = tenPages)
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.PEN)
        drawOnFirstPage(0.2f, 0.5f, 0.8f, 0.5f)
        compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
        compose.onNodeWithText(context.getString(R.string.export_annotated)).performScrollTo().performClick()
        compose.waitForIdle()

        val settled = exported.single().settle()

        assertTrue(settled.isCompleted)
        assertEquals(1, journal.kept[tenPages.id]?.size)
    }

    @Test
    fun aSignedBookIsAnnotatedWithoutAWarningSinceItsFileIsLeftAlone() {
        val pages = FakePages().apply { isSigned = true }
        show(pages, of = tenPages)

        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(AnnotateTags.DONE).assertExists()
        assertEquals(Tool.PEN, checkNotNull(desk).state.value.tool)
    }

    @Test
    fun leavingTheBookKeepsWhatWasDrawnAndLeavesTheFileAlone() {
        val pages = FakePages()
        var showing by mutableStateOf(true)
        runBlocking { library.add(tenPages) }
        val viewModel = ReaderViewModel(tenPages.id, storage)
        compose.setContent { if (showing) ReaderScreen(viewModel, toolsFor(pages), onClose = {}) }
        compose.waitForIdle()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        pick(Tool.PEN)
        drawOnFirstPage(0.2f, 0.5f, 0.8f, 0.5f)
        compose.waitForIdle()

        showing = false
        compose.waitForIdle()

        assertEquals(0, pages.annotations.inFile.size)
        assertEquals(1, journal.kept[tenPages.id]?.size)
    }

    private fun firstPage() = compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0)))

    /** Drags a finger across the first page's picture; positions are fractions of the picture. */
    private fun drawOnFirstPage(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        firstPage().performTouchInput {
            swipe(Offset(width * fromX, height * fromY), Offset((width - 1) * toX, height * toY))
        }
    }

    @Test
    fun aPageThatCannotBeDrawnSaysSo() {
        show(FakePages(drawable = false))

        compose.onNodeWithText(context.getString(R.string.reader_cannot_draw)).assertIsDisplayed()
    }

    @Test
    fun aBookThatIsGoneSaysSo() {
        show(inLibrary = false)

        compose.onNodeWithText(context.getString(R.string.reader_missing)).assertIsDisplayed()
    }

    @Test
    fun theBackButtonLeavesTheBookAndItsPagesAreReleased() {
        runBlocking { library.add(book) }
        val pages = FakePages()
        var showing by mutableStateOf(true)
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent {
            if (showing) ReaderScreen(viewModel, toolsFor(pages), onClose = { closes++ })
        }

        compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
        assertEquals(1, closes)

        assertFalse(pages.closed)
        showing = false
        compose.waitForIdle()
        assertTrue(pages.closed)
    }
}
