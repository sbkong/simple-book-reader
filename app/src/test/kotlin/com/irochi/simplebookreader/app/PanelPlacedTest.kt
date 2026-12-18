package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LocalPlacesChoice
import com.irochi.simplebookreader.app.common.PlacesChoice
import com.irochi.simplebookreader.app.common.Standing
import com.irochi.simplebookreader.app.common.MoreLook
import com.irochi.simplebookreader.app.common.moreAt
import com.irochi.simplebookreader.app.common.showingMoreToScroll
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PanelPlace
import com.irochi.simplebookreader.domain.reading.PanelPlaces
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The panel of an open book stands at the side of the screen the reader chose for it, as large
 * as they chose: lying over the book, and pinned beside it. A row that scrolls on shows that it does.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
@RunWith(RobolectricTestRunner::class)
class PanelPlacedTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "A book", BookFormat.PDF, PageCount(10), 1L)
    private var list by mutableStateOf(PanelPlaces.LIST)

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
        compose.setContent {
            val places = PlacesChoice(PanelPlaces(list = list)) { list = it.list }
            CompositionLocalProvider(LocalPlacesChoice provides places) { ReaderScreen(viewModel, tools, onClose = {}) }
        }
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun bounds(tag: String): Rect = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun acrossOf(tag: String) = bounds(tag).let { it.left to it.right }

    private fun downOf(tag: String) = bounds(tag).let { it.top to it.bottom }

    private fun there(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun broughtOutThePanelLiesOverTheBookAtItsSideAndATouchOnTheBookPutsItAway() {
        list = PanelPlace(BoxSide.RIGHT, 300)
        show()
        val whole = bounds(ReaderTags.PAGE)
        assertFalse("nothing dims the book while the panel is away", there(BookTags.PANEL_SCRIM))

        tap(BookTags.CONTENTS)

        val panel = bounds(BookTags.PANEL_OVER)
        assertEquals("along the right, 300 across", 980f to 1280f, panel.left to panel.right)
        assertEquals("the book keeps the whole screen under it", whole, bounds(ReaderTags.PAGE))
        assertTrue(there(BookTags.PANEL_SCRIM))

        tap(BookTags.PANEL_SCRIM)
        assertFalse("the panel is away again", there(BookTags.PANEL_SCRIM))
        // It is still there, past the right edge, to come back as it was left.
        compose.onNodeWithTag(BookTags.PANEL_OVER).assertIsNotDisplayed()
    }

    @Test
    fun pinnedThePanelStandsAtItsSideAndTheBookHasTheRest() {
        list = PanelPlace(BoxSide.RIGHT, 300)
        show()
        tap(BookTags.CONTENTS)
        tap(BookTags.PANEL_PIN)

        assertEquals(980f to 1280f, acrossOf(BookTags.PANEL_PINNED))
        assertEquals("the book has what is left of it", 0f to 980f, acrossOf(ReaderTags.PAGE))

        list = PanelPlace(BoxSide.BOTTOM, 240)
        compose.waitForIdle()
        assertEquals("along the bottom, 240 tall", 560f to 800f, downOf(BookTags.PANEL_PINNED))
        assertEquals(0f to 560f, downOf(ReaderTags.PAGE))
        assertEquals(1280f, bounds(BookTags.PANEL_PINNED).width)

        list = PanelPlace(BoxSide.TOP, 640)
        compose.waitForIdle()
        assertEquals("beside the book it leaves the book some room", 0f to 560f, downOf(BookTags.PANEL_PINNED))
        assertEquals(560f to 800f, downOf(ReaderTags.PAGE))

        list = PanelPlaces.LIST
        compose.waitForIdle()
        assertEquals("along the left as it comes", 0f to 360f, acrossOf(BookTags.PANEL_PINNED))
    }

    @Test
    fun aPanelIsMovedOffItsOwnSideByAsMuchOfItAsIsOutOfSight() {
        val across = 300.dp
        assertEquals(IntOffset(-300, 0), Standing(BoxSide.LEFT, across).awayBy(300, 1f))
        assertEquals(IntOffset(150, 0), Standing(BoxSide.RIGHT, across).awayBy(300, 0.5f))
        assertEquals(IntOffset(0, -300), Standing(BoxSide.TOP, across).awayBy(300, 1f))
        assertEquals(IntOffset(0, 75), Standing(BoxSide.BOTTOM, across).awayBy(300, 0.25f))
        assertEquals(IntOffset.Zero, Standing(BoxSide.BOTTOM, across).awayBy(300, 0f))
    }

    @Test
    fun aRowThatGoesOnOutOfSightAsksForAMarkAtTheEndThereIsMoreAt() {
        var toTheEnd: () -> Unit = {}
        var canScroll = false to false
        compose.setContent {
            MaterialTheme {
                Surface {
                    val scroll = rememberScrollState()
                    val scope = rememberCoroutineScope()
                    toTheEnd = { scope.launch { scroll.scrollTo(scroll.maxValue) } }
                    canScroll = scroll.canScrollBackward to scroll.canScrollForward
                    val row = Modifier.width(200.dp).height(48.dp).showingMoreToScroll(scroll).testTag("row")
                    Row(row.horizontalScroll(scroll)) {
                        Box(Modifier.width(600.dp).height(48.dp))
                    }
                }
            }
        }
        compose.waitForIdle()
        assertEquals("more to the right only", false to true, canScroll)

        toTheEnd()
        compose.waitForIdle()
        assertEquals("more to the left only", true to false, canScroll)
    }

    @Test
    fun theMarkOfMoreIsASmallArrowAtThatEndOfTheRowAndNothingAtTheOther() {
        assertEquals("at the end", false to true, darkAtTheEnds(markedAt(end = true)))
        assertEquals("at the beginning", true to false, darkAtTheEnds(markedAt(end = false)))
    }

    @Test
    fun aColumnIsMarkedAtItsTopAndItsBottomInTheSameWay() {
        fun upright(end: Boolean) = markedAt(end, upright = true)

        assertEquals("at the bottom", false to true, darkAtTheEnds(turned(upright(end = true))))
        assertEquals("at the top", true to false, darkAtTheEnds(turned(upright(end = false))))
        assertEquals("48 across and 200 down", ROW_TALL to ROW_WIDE, upright(true).width to upright(true).height)
    }

    /** A picture laid on its side, so that what ran down it runs along it. */
    private fun turned(picture: Bitmap): Bitmap {
        val lying = Bitmap.createBitmap(picture.height, picture.width, Bitmap.Config.ARGB_8888)
        for (x in 0 until picture.width) for (y in 0 until picture.height) lying.setPixel(y, x, picture.getPixel(x, y))
        return lying
    }

    /** A white row 200 by 48, or a column 48 by 200, with the mark of more drawn at one end of it. */
    private fun markedAt(end: Boolean, upright: Boolean = false): Bitmap {
        val wide = if (upright) ROW_TALL else ROW_WIDE
        val tall = if (upright) ROW_WIDE else ROW_TALL
        val picture = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888)
        picture.eraseColor(android.graphics.Color.WHITE)
        val size = Size(wide.toFloat(), tall.toFloat())
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(picture.asImageBitmap()), size) {
            moreAt(end, MoreLook(ground = Color.White, mark = Color.Black, upright = upright))
        }
        return picture
    }

    /** Whether the picture has the dark lines of an arrow near its left end, and near its right. */
    private fun darkAtTheEnds(picture: Bitmap): Pair<Boolean, Boolean> {
        fun darkWithin(columns: IntRange) = columns.any { x ->
            (0 until picture.height).any { y -> android.graphics.Color.green(picture.getPixel(x, y)) < DARK }
        }
        return darkWithin(0 until EDGE) to darkWithin(picture.width - EDGE until picture.width)
    }

    private companion object {
        const val DARK = 140
        const val EDGE = 16
        const val ROW_WIDE = 200
        const val ROW_TALL = 48
    }
}
