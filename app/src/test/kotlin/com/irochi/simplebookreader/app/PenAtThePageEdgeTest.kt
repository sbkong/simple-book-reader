package com.irochi.simplebookreader.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.DrawnLine
import com.irochi.simplebookreader.app.annotate.partsInside
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A line that runs off the page it began on is kept only as far as the page's edge. */
@RunWith(RobolectricTestRunner::class)
class PenAtThePageEdgeTest {
    @get:Rule
    val compose = createComposeRule()

    private val room = IntSize(100, 200)

    /** A line through the spots given as across, down, across, down and so on. */
    private fun line(vararg numbers: Float, pressures: List<Float> = emptyList()) =
        DrawnLine(numbers.toList().chunked(2).map { (x, y) -> Offset(x, y) }, pressures)

    @Test
    fun aLineThatStaysOnThePageIsKeptWhole() {
        val drawn = line(10f, 10f, 50f, 60f, 100f, 200f)

        val parts = partsInside(drawn, room)

        assertEquals(listOf(drawn.spots), parts.map { it.spots })
    }

    @Test
    fun aLineThatLeavesThePageEndsWhereItCrossesTheEdgeAndNotFurtherDownIt() {
        // Off to the right half way along, then a long way down beside the page.
        val drawn = line(60f, 40f, 140f, 80f, 160f, 180f)

        val parts = partsInside(drawn, room)

        assertEquals(listOf(listOf(Offset(60f, 40f), Offset(100f, 60f))), parts.map { it.spots })
    }

    @Test
    fun aLineThatComesBackOntoThePageIsKeptAsTwoLines() {
        val drawn = line(80f, 50f, 120f, 50f, 120f, 150f, 80f, 150f)

        val parts = partsInside(drawn, room)

        assertEquals(
            listOf(
                listOf(Offset(80f, 50f), Offset(100f, 50f)),
                listOf(Offset(100f, 150f), Offset(80f, 150f)),
            ),
            parts.map { it.spots },
        )
    }

    @Test
    fun everyEdgeCutsALineAndACornerCutsItAtTheEdgeMetFirst() {
        assertEquals(Offset(0f, 30f), partsInside(line(20f, 30f, -20f, 30f), room).single().spots.last())
        assertEquals(Offset(30f, 0f), partsInside(line(30f, 20f, 30f, -20f), room).single().spots.last())
        assertEquals(Offset(30f, 200f), partsInside(line(30f, 180f, 30f, 220f), room).single().spots.last())
        // Out past the bottom right corner: the right side is met first.
        val corner = partsInside(line(90f, 150f, 110f, 250f), room).single().spots.last()
        assertEquals(100f, corner.x, 0.001f)
        assertEquals(200f, corner.y, 0.001f)
        val sooner = partsInside(line(90f, 150f, 130f, 210f), room).single().spots.last()
        assertEquals(Offset(100f, 165f), sooner)
    }

    @Test
    fun howHardThePenPressedIsKeptForThePartOnThePageAndWorkedOutAtTheEdge() {
        val drawn = line(60f, 40f, 140f, 40f, pressures = listOf(0.2f, 0.6f))

        val part = partsInside(drawn, room).single()

        assertEquals(0.2f, part.pressures[0], 0.0001f)
        assertEquals("half way between, where the edge is", 0.4f, part.pressures[1], 0.0001f)
        assertEquals(2, part.pressures.size)
        assertEquals(emptyList<Float>(), partsInside(line(60f, 40f, 140f, 40f), room).single().pressures)
    }

    @Test
    fun aLineWhollyOffThePageLeavesNothingAndAMereTouchOnItIsKept() {
        assertEquals(emptyList<DrawnLine>(), partsInside(line(120f, 10f, 150f, 90f), room))
        assertEquals(1, partsInside(line(20f, 20f), room).size)
        assertEquals(emptyList<DrawnLine>(), partsInside(line(), room))
    }

    @Test
    fun aPenDrawnOffTheSideOfThePageLeavesNoLineDownThePagesEdge() {
        val library = InMemoryLibrary()
        val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
        runBlocking { library.add(book) }
        var desk: AnnotationDesk? = null
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val tools = ReaderTools(
            openPages = { FakePages() },
            onExport = { },
            deskFor = { opened, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(opened.id, InMemoryJournal(), file, scope, InMemoryPens()).also { desk = it }
            },
        )
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).performTouchInput {
            down(Offset(width * 0.5f, height * 0.45f))
            moveTo(Offset(width * 0.9f, height * 0.5f))
            moveTo(Offset(width * 1.3f, height * 0.55f))
            moveTo(Offset(width * 1.3f, height * 0.8f))
            up()
        }
        compose.waitForIdle()

        val stroke = (checkNotNull(desk).state.value.drafts.pending.single() as PageAnnotation.Ink).stroke
        assertEquals("the line ends at the page's edge", 1f, stroke.points.last().x, 0.001f)
        assertEquals(1, stroke.points.count { it.x > 0.999f })
        assertTrue("and no lower than where it crossed: ${stroke.points.last().y}", stroke.points.last().y < 0.53f)
    }
}
