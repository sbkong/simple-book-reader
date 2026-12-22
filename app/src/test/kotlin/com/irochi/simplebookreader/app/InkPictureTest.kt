package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkWanted
import com.irochi.simplebookreader.app.annotate.InkWork
import com.irochi.simplebookreader.app.annotate.LocalInkWork
import com.irochi.simplebookreader.app.annotate.PagePlacement
import com.irochi.simplebookreader.app.annotate.StillInk
import com.irochi.simplebookreader.app.annotate.painted
import com.irochi.simplebookreader.app.annotate.seeThrough
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * A page's annotations are painted once into pictures and shown from those, so that a page with
 * much drawn on it turns as easily as a clean one. The pictures must show what drawing line by
 * line shows.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class InkPictureTest {
    @get:Rule
    val compose = createComposeRule()

    private val page = PageIndex(0)
    private val red = InkColor(0xFFD32F2F.toInt())
    private val yellow = InkColor(0x80FFEB3B.toInt())

    private fun pen(y: Float) = PageAnnotation.Ink(
        page,
        Stroke(listOf(PagePoint(0.1f, y), PagePoint(0.9f, y)), red, 0.02f, PenKind.PEN, listOf(0.2f, 0.9f)),
    )

    private fun marker(y: Float) = PageAnnotation.Ink(
        page,
        Stroke(listOf(PagePoint(0.1f, y), PagePoint(0.9f, y)), yellow, 0.06f, PenKind.HIGHLIGHTER),
    )

    private var state by mutableStateOf(DeskState())
    private var enlarged by mutableStateOf(false)

    /** A grey page 200 x 200 with [state]'s annotations on it, painted into pictures at once. */
    private fun show() {
        val work = InkWork(Dispatchers.Unconfined, afterMillis = 0)
        compose.setContent {
            CompositionLocalProvider(LocalInkWork provides work) {
                Box(Modifier.size(200.dp).background(Color(GREY)).testTag("paper")) {
                    StillInk(page, ContentBounds.WHOLE_PAGE, state, Modifier.size(200.dp), enlarged)
                }
            }
        }
        compose.waitForIdle()
    }

    private fun drawn(vararg annotations: PageAnnotation) {
        state = DeskState(drafts = Drafts.waiting(annotations.toList()))
        compose.waitForIdle()
    }

    private fun paper(): Bitmap = compose.onNodeWithTag("paper").captureToImage().asAndroidBitmap()

    private fun pixels(picture: Bitmap): List<Int> =
        (0 until picture.height).flatMap { y -> (0 until picture.width).map { x -> picture.getPixel(x, y) } }

    private fun isRed(color: Int) = android.graphics.Color.red(color) > 180 && android.graphics.Color.green(color) < 90

    @Test
    fun picturesShowTheSameAsLinesDoIncludingAHighlightersColourOnThePage() {
        state = DeskState(drafts = Drafts.waiting(listOf(marker(0.3f), pen(0.6f))))
        show()

        val fromPictures = paper()

        assertTrue("the pen's line", pixels(fromPictures).count(::isRed) > 100)
        // Half-strong yellow multiplied with grey: darker than the yellow itself and still yellowish.
        val marked = fromPictures.getPixel(100, 60)
        assertTrue("red stays: ${android.graphics.Color.red(marked)}", android.graphics.Color.red(marked) in 110..135)
        val blue = android.graphics.Color.blue(marked)
        assertTrue("blue is taken: $blue", blue in 60..90)
        assertEquals("paper away from any line is untouched", GREY.toInt(), fromPictures.getPixel(100, 180))
    }

    @Test
    fun aNewLineIsSeenAtOnceAndALineTakenBackIsGone() {
        show()
        drawn(pen(0.3f))
        assertTrue(pixels(paper()).count(::isRed) > 100)
        val one = pixels(paper()).count(::isRed)

        drawn(pen(0.3f), pen(0.7f))
        assertTrue("two lines: more red than one", pixels(paper()).count(::isRed) > one + 100)

        drawn()
        assertEquals(0, pixels(paper()).count(::isRed))
    }

    @Test
    fun anEnlargedPageIsDrawnLineByLineAndShowsTheSame() {
        state = DeskState(drafts = Drafts.waiting(listOf(pen(0.4f))))
        show()
        val fromPictures = pixels(paper()).count(::isRed)

        enlarged = true
        compose.waitForIdle()

        val lineByLine = pixels(paper()).count(::isRed)
        assertTrue("$fromPictures against $lineByLine", kotlin.math.abs(fromPictures - lineByLine) < fromPictures / 10)
    }

    @Test
    fun drawnLineByLineAHighlighterLiesUnderWhatCoversAsItDoesInThePictures() {
        // The highlighter came after the pen, over the same letters.
        state = DeskState(drafts = Drafts.waiting(listOf(pen(0.3f), marker(0.3f))))
        show()
        val fromPictures = paper().getPixel(100, 60)

        enlarged = true
        compose.waitForIdle()

        val lineByLine = paper().getPixel(100, 60)
        val apart = android.graphics.Color.blue(fromPictures) - android.graphics.Color.blue(lineByLine)
        assertTrue("the pen's line is not marked over: $apart", kotlin.math.abs(apart) < CLOSE)
    }

    @Test
    fun seeThroughInkGoesIntoOnePictureAndInkThatCoversIntoAnother() {
        val room = IntSize(100, 100)
        val place = PagePlacement(ContentBounds.WHOLE_PAGE)
        fun of(vararg annotations: PageAnnotation) = painted(InkWanted(annotations.toList(), place, room), Density(1f))

        val both = of(marker(0.3f), pen(0.6f))
        assertNotNull(both.marking)
        assertNotNull(both.solid)
        assertEquals(room, both.room)
        assertNull("no pen, no picture of pens", of(marker(0.3f)).solid)
        assertNull(of(pen(0.3f)).marking)

        val solid = checkNotNull(both.solid).asAndroidBitmap()
        assertTrue("the pen's line is in the picture of what covers", isRed(solid.getPixel(50, 60)))
        assertEquals("and nothing of the highlighter's", 0, solid.getPixel(50, 30))
    }

    @Test
    fun whatShowsThePageThroughItIsToldFromWhatCovers() {
        assertTrue(marker(0.3f).seeThrough)
        assertFalse(pen(0.3f).seeThrough)
        assertFalse(PageAnnotation.Note(page, PagePoint(0.5f, 0.5f), "note").seeThrough)
        val box = ContentBounds(0.1f, 0.1f, 0.5f, 0.2f)
        assertTrue(PageAnnotation.Highlight(page, listOf(box), yellow).seeThrough)
        val strong = PageAnnotation.Highlight(page, listOf(box), red)
        assertTrue("marked text shows through however strongly it is marked", strong.seeThrough)
    }

    @Test
    fun nothingIsPaintedForAPageWithoutAnnotationsOrWithoutASize() {
        val place = PagePlacement(ContentBounds.WHOLE_PAGE)

        assertTrue(InkWanted(emptyList(), place, IntSize(100, 100)).nothing)
        assertTrue(InkWanted(listOf(pen(0.3f)), place, IntSize.Zero).nothing)
        assertTrue(InkWanted(listOf(pen(0.3f)), place, IntSize(100, 0)).nothing)
        assertFalse(InkWanted(listOf(pen(0.3f)), place, IntSize(100, 100)).nothing)
    }

    private companion object {
        const val GREY = 0xFF808080
        const val CLOSE = 8
    }
}
