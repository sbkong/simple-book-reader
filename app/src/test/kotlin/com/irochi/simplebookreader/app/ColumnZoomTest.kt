package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.reader.ColumnStep
import com.irochi.simplebookreader.app.reader.ColumnZoom
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderState
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The long column of pages is enlarged and shrunk with two fingers, as pages that are turned are. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class ColumnZoomTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val layouts = InMemoryReadingLayouts()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(10), 1L)
    private val pages = FakePages()
    private lateinit var viewModel: ReaderViewModel

    private fun show() {
        runBlocking { library.add(book) }
        layouts.layouts[book.id] = ReadingLayout(ViewMode.Continuous, PageTurnDirection.LEFT_TO_RIGHT)
        val storage = ReaderStorage(library, InMemoryReadingPositions(), layouts, InMemoryBookmarks())
        viewModel = ReaderViewModel(book.id, storage)
        val tools = ReaderTools(
            openPages = { pages },
            onExport = { },
            deskFor = { opened, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(opened.id, InMemoryJournal(), file, scope, InMemoryPens())
            },
        )
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()
    }

    private fun column() = compose.onNodeWithTag(ReaderTags.PAGE)

    private fun percent(): Int =
        column().fetchSemanticsNode().config[SemanticsProperties.StateDescription].removeSuffix("%").toInt()

    private fun pageRead(): Int = (viewModel.state.value as ReaderState.Reading).page.value

    /** Where the first page's left and right edges are on the screen, whether or not the screen shows them. */
    private fun firstPageEdges(): Pair<Float, Float> {
        val page = compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).fetchSemanticsNode().layoutInfo.coordinates
        return page.localToRoot(Offset.Zero).x to page.localToRoot(Offset(page.size.width.toFloat(), 0f)).x
    }

    private fun firstPageWidth() = firstPageEdges().let { (left, right) -> right - left }

    /** Two fingers that land close together in the upper part of the column and move apart, or the other way round. */
    private fun pinch(from: Float, to: Float) = column().performTouchInput {
        val y = height * 0.25f
        pinch(
            start0 = Offset(centerX - from, y),
            end0 = Offset(centerX - to, y),
            start1 = Offset(centerX + from, y),
            end1 = Offset(centerX + to, y),
        )
    }

    @Test
    fun spreadingTwoFingersEnlargesTheColumnAndItsPagesAreRedrawnSharper() {
        show()
        assertEquals(100, percent())
        val fitted = pages.boxes.last()
        val width = firstPageWidth()

        pinch(from = 20f, to = 120f)
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        compose.waitForIdle()

        assertTrue("enlarged: ${percent()}%", percent() > 150)
        assertTrue("the page is wider on the screen", firstPageWidth() > width * 1.5f)
        assertTrue("redrawn larger than $fitted: ${pages.boxes.last()}", pages.boxes.last().width > fitted.width)
        assertEquals("the page being read is the same", 0, pageRead())
    }

    @Test
    fun bringingTwoFingersTogetherShrinksItBackAndNoFurtherThanItsFit() {
        show()
        pinch(from = 20f, to = 120f)
        compose.waitForIdle()

        pinch(from = 60f, to = 5f)
        pinch(from = 60f, to = 5f)
        compose.waitForIdle()

        assertEquals(100, percent())
    }

    @Test
    fun anEnlargedColumnStillScrollsWithOneFingerAndIsDraggedSideways() {
        show()
        pinch(from = 20f, to = 120f)
        compose.waitForIdle()
        val before = firstPageEdges().first

        column().performTouchInput { swipeRight(startX = centerX - 100f, endX = centerX + 100f) }
        compose.waitForIdle()
        val after = firstPageEdges().first
        assertTrue("dragged to the right: $before to $after", after > before)

        repeat(3) { column().performTouchInput { swipeUp() } }
        compose.waitForIdle()
        assertTrue("scrolled on: ${pageRead()}", pageRead() > 0)
    }

    @Test
    fun withAToolInHandTwoFingersStillEnlargeTheColumn() {
        show()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        pinch(from = 20f, to = 120f)
        compose.waitForIdle()

        assertTrue("enlarged: ${percent()}%", percent() > 150)
    }

    private val area = IntSize(800, 1200)

    @Test
    fun whatIsUnderTheFingersStaysUnderThemWhileTheColumnIsEnlarged() {
        val column = ColumnZoom()

        val scrolled = column.moved(ColumnStep(zoom = 2f, focus = Offset(400f, 600f)), area)

        assertEquals(2f, column.zoom.scale, 0.001f)
        assertEquals("fingers in the middle leave it in the middle", 0f, column.zoom.panX, 0.001f)
        // The spot 600 down the screen was 600 down the column and is now 300 down it: 300 more must be scrolled past.
        assertEquals(300f, scrolled, 0.001f)
    }

    @Test
    fun fingersAtOneSideEnlargeTowardThatSideAndTheColumnNeverLeavesTheScreensEdge() {
        val column = ColumnZoom()

        val unused = column.moved(ColumnStep(zoom = 2f, focus = Offset(0f, 0f)), area)

        assertEquals("the left edge stays at the left edge", 400f, column.zoom.panX, 0.001f)
        column.dragged(5_000f, area)
        assertEquals(400f, column.zoom.panX, 0.001f)
        column.dragged(-5_000f, area)
        assertEquals(-400f, column.zoom.panX, 0.001f)
        assertEquals(0f, unused, 0.001f)
    }

    @Test
    fun twoFingersMovingTogetherScrollTheColumnByAsMuchAsItShows() {
        val column = ColumnZoom()
        val up = ColumnStep(pan = Offset(0f, -50f))
        assertEquals("up the screen is on through the book", 50f, column.moved(up, area), 0.001f)

        assertEquals(300f, column.moved(ColumnStep(zoom = 2f, focus = Offset(400f, 600f)), area), 0.001f)
        assertEquals("enlarged twice, half as much", 25f, column.moved(up, area), 0.001f)
        column.dragged(30f, area)
        assertEquals(30f, column.zoom.panX, 0.001f)
    }

    private companion object {
        const val SETTLE_MILLIS = 1_000L
    }
}
