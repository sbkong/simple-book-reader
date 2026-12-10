package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.Glyph
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.ToolGlyph
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.reading.ContentBounds
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The tool box's pictures and what the selection tool shows are really drawn, and their pixels looked at. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class ToolDrawingTest {
    @get:Rule
    val compose = createComposeRule()

    private val page = PageIndex(0)
    private val pens = InMemoryPens()
    private val desk = AnnotationDesk(
        BookId("b1"), InMemoryJournal(), FakeAnnotationFile(), CoroutineScope(Dispatchers.Unconfined), pens,
    )
    private val nothing = object : InkActions {
        override fun drew(annotation: PageAnnotation) = Unit

        override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) = Unit

        override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = Unit

        override fun askNote(page: PageIndex, at: PagePoint) = Unit
    }

    private fun line(y: Float) = PageAnnotation.Ink(
        page,
        Stroke(listOf(PagePoint(0.3f, y), PagePoint(0.5f, y)), InkColor(0xFFD32F2F.toInt()), 0.02f, PenKind.PEN),
    )

    /** Where in the picture the colour is one that is [wanted]: across and down, in pixels. */
    private fun pixels(picture: Bitmap, wanted: (Int) -> Boolean): List<Pair<Int, Int>> =
        (0 until picture.height).flatMap { y ->
            (0 until picture.width).filter { x -> wanted(picture.getPixel(x, y)) }.map { it to y }
        }

    private fun red(color: Int) = android.graphics.Color.red(color)

    private fun green(color: Int) = android.graphics.Color.green(color)

    private fun blue(color: Int) = android.graphics.Color.blue(color)

    private fun isRed(color: Int) = red(color) > 180 && green(color) < 90 && blue(color) < 90

    private fun isBoxBlue(color: Int) = blue(color) > 170 && red(color) < 90 && green(color) in 80..170

    private fun isInk(color: Int) = red(color) < 120 && green(color) < 120

    private fun isOrange(color: Int) = red(color) > 200 && green(color) in 90..160 && blue(color) < 60

    @Test
    fun everyPictureOnTheToolBoxDrawsSomethingAndATapeShowsItsColour() {
        compose.setContent {
            Column {
                Glyph.entries.forEach { glyph ->
                    Box(Modifier.size(26.dp).background(Color.White).testTag("glyph-$glyph")) {
                        ToolGlyph(glyph, Color(0xFFF57C00))
                    }
                }
            }
        }

        Glyph.entries.forEach { glyph ->
            val picture = compose.onNodeWithTag("glyph-$glyph").captureToImage().asAndroidBitmap()

            val marked = pixels(picture) { isInk(it) || isOrange(it) }
            assertTrue("$glyph draws something", marked.size > 8)
            assertTrue("$glyph stays in its 24 dp square", marked.all { (x, y) -> x <= 24 && y <= 24 })
        }
    }

    @Test
    fun theTapesPictureIsFilledWithTheTapesOwnColour() {
        compose.setContent {
            Box(Modifier.size(48.dp).background(Color.White).testTag("tape")) {
                ToolGlyph(Glyph.TAPE, Color(0xFFF57C00))
            }
        }

        val picture = compose.onNodeWithTag("tape").captureToImage().asAndroidBitmap()

        assertTrue(pixels(picture, ::isOrange).size > 40)
    }

    /** Shows one page 300 x 300 with the selection tool in hand; the desk decides what is picked. */
    private fun showPage() {
        desk.pick(Tool.SELECT)
        compose.setContent {
            val state by desk.state.collectAsState()
            Box(Modifier.size(SIDE.dp).background(Color.White).testTag("paper")) {
                val ink = InkLayer(state, nothing, selecting = desk.selecting, touchUps = desk.touchUps)
                PageInk(page, ContentBounds.WHOLE_PAGE, ink, Modifier.matchParentSize())
            }
        }
    }

    private fun paper() = compose.onNodeWithTag("paper").captureToImage().asAndroidBitmap()

    @Test
    fun whatIsPickedIsDrawnWithABoxAroundItAndWhatIsNotPickedIsDrawnAsEver() {
        desk.drew(line(0.3f))
        desk.drew(line(0.7f))
        showPage()
        assertEquals("nothing is picked yet", 0, pixels(paper(), ::isBoxBlue).size)

        desk.selecting.selectAll(page)
        compose.waitForIdle()

        val picture = paper()
        val red = pixels(picture, ::isRed)
        assertTrue("both lines are still drawn", red.any { it.second < 110 } && red.any { it.second > 190 })
        val box = pixels(picture, ::isBoxBlue)
        assertTrue("a box is drawn round them", box.size > 30)
        val across = box.minOf { it.first } to box.maxOf { it.first }
        assertTrue("the box runs from the lines' left ends to their right ends: $across", across.first in 75..95)
        assertTrue("$across", across.second in 145..165)
    }

    @Test
    fun whatIsPickedFollowsTheFingerWhileItIsDraggedAndTheFilesOwnLinesFollowToo() {
        desk.drew(line(0.4f))
        desk.drew(line(0.6f))
        showPage()
        desk.selecting.selectAll(page)
        compose.waitForIdle()

        // Taken hold of in the middle of the box, well away from its corners.
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput {
            down(Offset(120f, 150f))
            moveTo(Offset(120f, 200f))
            moveTo(Offset(120f, 250f))
        }
        compose.waitForIdle()

        val heights = pixels(paper(), ::isRed).map { it.second }.distinct()
        assertTrue("the lines are drawn where the finger has taken them: $heights", heights.all { it > 205 })
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput { up() }
    }

    @Test
    fun whatIsPickedGrowsUnderTheFingerWhileACornerIsDragged() {
        desk.drew(line(0.4f))
        desk.drew(line(0.5f))
        showPage()
        desk.selecting.selectAll(page)
        compose.waitForIdle()
        val before = pixels(paper(), ::isRed).maxOf { it.first }

        // The lines run from 90 to 150 across, at 120 and 150 down: the corner taken is the lower right one.
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput {
            down(Offset(150f, 150f))
            moveTo(Offset(200f, 175f))
            moveTo(Offset(240f, 195f))
        }
        compose.waitForIdle()

        val during = pixels(paper(), ::isRed).maxOf { it.first }
        assertTrue("it reaches further right while it is being made larger: $before then $during", during > before + 60)
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput { up() }
    }

    @Test
    fun theLoopBeingDrawnIsShownAsARectangleWhenThatIsHowTheReaderSelects() {
        pens.kept.value = Pens(more = MoreTools(boxSelect = true))
        showPage()

        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput {
            down(Offset(60f, 60f))
            moveTo(Offset(150f, 135f))
            moveTo(Offset(225f, 210f))
        }
        compose.waitForIdle()

        val loop = pixels(paper(), ::isBoxBlue)
        assertTrue(loop.size > 30)
        val across = loop.minOf { it.first } to loop.maxOf { it.first }
        assertTrue("$across", across.first in 52..68 && across.second in 217..233)
        assertTrue("its sides are straight: there is blue along the top", loop.count { it.second in 56..64 } > 20)
        compose.onNodeWithTag(AnnotateTags.SELECTION_AREA).performTouchInput { up() }
    }

    private companion object {
        const val SIDE = 300
    }
}
