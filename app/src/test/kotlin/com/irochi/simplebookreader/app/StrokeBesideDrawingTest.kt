package com.irochi.simplebookreader.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.LocalPagesOnScreen
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.PageOnScreen
import com.irochi.simplebookreader.app.annotate.PagesOnScreen
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.asOneStroke
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Two pages side by side with a stroke over both: picked on one page, its stretch on the other is
 * drawn there all the same, and follows while what is picked is dragged.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class StrokeBesideDrawingTest {
    @get:Rule
    val compose = createComposeRule()

    private val left = PageIndex(0)
    private val right = PageIndex(1)
    private val pages = PagesOnScreen()
    private val desk = AnnotationDesk(
        BookId("b1"), InMemoryJournal(), FakeAnnotationFile(), CoroutineScope(Dispatchers.Unconfined), InMemoryPens(),
    )
    private val nothing = object : InkActions {
        override fun drew(annotation: PageAnnotation) = Unit

        override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) {
            desk.eraseAt(page, at, pageAspect, starts)
        }

        override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = Unit

        override fun askNote(page: PageIndex, at: PagePoint) = Unit
    }

    private fun line(on: PageIndex, from: Float, to: Float) = PageAnnotation.Ink(
        on,
        Stroke(listOf(PagePoint(from, HEIGHT), PagePoint(to, HEIGHT)), InkColor(RED), 0.02f, PenKind.PEN),
    )

    private fun isRed(color: Int) =
        android.graphics.Color.red(color) > 180 && android.graphics.Color.green(color) < 90

    private fun isBoxBlue(color: Int) =
        android.graphics.Color.blue(color) > 170 && android.graphics.Color.red(color) < 90

    /** The heights at which [wanted] pixels are found on the page tagged [tag]. */
    private fun rowsOn(tag: String, wanted: (Int) -> Boolean): List<Int> {
        val picture = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        val across = 0 until picture.width
        return (0 until picture.height).filter { y -> across.any { x -> wanted(picture.getPixel(x, y)) } }
    }

    /** The two pages with a stroke over both, picked on the left one. */
    private fun showBothWithTheStrokePicked() {
        showBoth(Tool.SELECT, listOf(line(left, 0.5f, 1f), line(right, 0f, 0.5f)).asOneStroke("s1"))
        desk.selecting.selectAll(listOf(left, right))
        compose.waitForIdle()
    }

    /** Shows the two pages side by side, 150 x 150 each, with [lines] drawn and [tool] in hand. */
    private fun showBoth(tool: Tool, lines: List<PageAnnotation>) {
        lines.forEach(desk::drew)
        desk.pick(tool)
        compose.setContent {
            val state by desk.state.collectAsState()
            val ink = InkLayer(state, nothing, selecting = desk.selecting, touchUps = desk.touchUps)
            CompositionLocalProvider(LocalPagesOnScreen provides pages) {
                Row {
                    listOf(left to "left", right to "right").forEach { (page, tag) ->
                        Box(Modifier.size(SIDE.dp).background(Color.White).testTag(tag)) {
                            PageInk(page, ContentBounds.WHOLE_PAGE, ink, Modifier.matchParentSize())
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun aPageNotYetLaidOutHasNoPageBesideItAndALoopOnItIsOnItAlone() {
        val seat = PageOnScreen(left)
        pages.put(seat)
        pages.put(PageOnScreen(right))

        assertNull(pages.beside(seat, Offset(500f, 10f)))
        val loop = pages.onEachPage(seat, listOf(Offset(15f, 30f)), IntSize(SIDE, SIDE))
        assertEquals(listOf(left to listOf(PagePoint(0.1f, 0.2f))), loop)
        pages.looping = seat to listOf(Offset(15f, 30f))
        assertEquals(emptyList<Offset>(), pages.loopBeside(PageOnScreen(right)))
    }

    @Test
    fun anEraserCarriedFromOnePageOntoTheOneBesideRubsOutThere() {
        val onTheLeft = line(left, 0.5f, 1f)
        showBoth(Tool.ERASER, listOf(onTheLeft, line(right, 0f, 0.5f)))

        // Put down on the left page clear of its line, and carried over the edge onto the right page's line.
        compose.onNodeWithTag("left").performTouchInput {
            down(Offset(100f, 100f))
            moveTo(Offset(190f, 100f))
            moveTo(Offset(190f, 45f))
            up()
        }
        compose.waitForIdle()

        assertEquals("the line on the page beside is gone", listOf(onTheLeft), desk.state.value.drafts.pending)
    }

    @Test
    fun aLoopCarriedOverBothPagesIsShownOnBothAndPicksOnBoth() {
        val lines = listOf(line(left, 0.5f, 1f), line(right, 0f, 0.5f))
        showBoth(Tool.SELECT, lines)

        compose.onAllNodesWithTag(AnnotateTags.SELECTION_AREA)[0].performTouchInput {
            down(Offset(60f, 30f))
            moveTo(Offset(240f, 30f))
            moveTo(Offset(240f, 60f))
            moveTo(Offset(60f, 60f))
        }
        compose.waitForIdle()
        val loop = rowsOn("right", ::isBoxBlue)
        assertTrue("the loop is drawn on the page beside as well: $loop", loop.isNotEmpty())
        assertTrue("$loop", loop.all { it in 25..65 })

        compose.onAllNodesWithTag(AnnotateTags.SELECTION_AREA)[0].performTouchInput { up() }
        compose.waitForIdle()

        val picked = desk.state.value.selection
        assertEquals(left, picked?.page)
        assertEquals(lines.take(1), picked?.drawn)
        assertEquals("the line on the page beside is picked with it", lines.drop(1), picked?.beside)
        assertTrue("and has a box of its own there", rowsOn("right", ::isBoxBlue).isNotEmpty())
        assertNull(pages.looping)
    }

    @Test
    fun theStretchOnThePageBesideIsDrawnOnceAndFollowsWhileWhatIsPickedIsDragged() {
        showBothWithTheStrokePicked()
        assertEquals(left, desk.state.value.selection?.page)
        val atRest = rowsOn("right", ::isRed)
        assertTrue("the stretch beside is drawn where it lies: $atRest", atRest.isNotEmpty())
        assertTrue("$atRest", atRest.all { it in 40..50 })

        compose.onAllNodesWithTag(AnnotateTags.SELECTION_AREA)[0].performTouchInput {
            down(Offset(112f, 45f))
            moveTo(Offset(112f, 60f))
            moveTo(Offset(112f, 75f))
        }
        compose.waitForIdle()

        val dragged = rowsOn("right", ::isRed)
        assertTrue("it has gone down with what is picked: $dragged", dragged.all { it in 70..80 })
        val here = rowsOn("left", ::isRed)
        assertTrue("on the page picked on too: $here", here.all { it in 70..80 })

        compose.onAllNodesWithTag(AnnotateTags.SELECTION_AREA)[0].performTouchInput { up() }
        compose.waitForIdle()
        assertNull("nothing is being moved once the finger has lifted", pages.moving)
        val kept = desk.state.value.drafts.pending.map { (it as PageAnnotation.Ink).stroke.points.first().y }
        assertEquals("both stretches were moved as far", listOf(0.5f, 0.5f), kept.map { Math.round(it * 10) / 10f })
        assertTrue("and are drawn there: ${rowsOn("right", ::isRed)}", rowsOn("right", ::isRed).all { it in 70..80 })
    }

    @Test
    fun aStrokeThatRunsOnOverAnotherPageDoesNotGoAcrossTheEdgeAndHasNoCornersToResizeItBy() {
        showBothWithTheStrokePicked()
        val box = rowsOn("left", ::isBoxBlue)
        assertTrue("the box is a thin frame with no round handles on its corners: $box", box.size in 1..8)

        // Taken hold of at the box's corner and dragged sideways and down: it moves down, and no larger.
        compose.onAllNodesWithTag(AnnotateTags.SELECTION_AREA)[0].performTouchInput {
            down(Offset(75f, 45f))
            moveTo(Offset(60f, 60f))
            moveTo(Offset(45f, 75f))
            up()
        }
        compose.waitForIdle()

        val kept = desk.state.value.drafts.pending.map { (it as PageAnnotation.Ink).stroke }
        assertEquals("not sideways, across the edge", listOf(0.5f, 0f), kept.map { it.points.first().x })
        assertEquals("as thick as it was", listOf(0.02f, 0.02f), kept.map { it.widthOfPage })
        assertTrue("moved down: ${kept.map { it.points.first().y }}", kept.all { it.points.first().y > 0.45f })
    }

    private companion object {
        const val SIDE = 150
        const val HEIGHT = 0.3f
        const val RED = 0xFFD32F2F.toInt()
    }
}
