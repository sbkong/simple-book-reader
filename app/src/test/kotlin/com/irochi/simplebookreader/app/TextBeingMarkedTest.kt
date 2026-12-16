package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.Selection
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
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
 * While the text highlighter is dragged, the page shows the text that lifting now would mark, and
 * the box around what is picked holds a broad line whole. The page is really drawn and its pixels
 * looked at.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class TextBeingMarkedTest {
    @get:Rule
    val compose = createComposeRule()

    private val page = PageIndex(0)

    /** Two lines of text: the end of one and the beginning of the next, as a mark over a line break is. */
    private val text = listOf(ContentBounds(0.5f, 0.2f, 0.9f, 0.3f), ContentBounds(0.1f, 0.6f, 0.5f, 0.7f))
    private val askedAlong = mutableListOf<List<PagePoint>>()
    private var found = text
    private val marked = mutableListOf<List<PagePoint>>()
    private var waiting by mutableStateOf(emptyList<PageAnnotation>())
    private val actions = object : InkActions {
        override fun drew(annotation: PageAnnotation) = Unit

        override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) = Unit

        override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = Unit

        override fun markTextAlong(page: PageIndex, along: List<PagePoint>) {
            marked += along
        }

        override suspend fun textAlong(page: PageIndex, along: List<PagePoint>): List<ContentBounds> {
            askedAlong += along
            return found
        }

        override fun askNote(page: PageIndex, at: PagePoint) = Unit
    }

    private fun show(tool: Tool, picked: Selection? = null) {
        compose.setContent {
            Box(Modifier.size(SIDE.dp).background(Color.White).testTag(PAPER)) {
                val state = DeskState(tool = tool, drafts = Drafts.waiting(waiting), selection = picked)
                PageInk(page, ContentBounds.WHOLE_PAGE, InkLayer(state, actions), Modifier.matchParentSize())
            }
        }
        compose.waitForIdle()
    }

    private fun paper() = compose.onNodeWithTag(PAPER)

    private fun picture(): Bitmap {
        compose.waitForIdle()
        return paper().captureToImage().asAndroidBitmap()
    }

    private fun at(picture: Bitmap, x: Float, y: Float): Int =
        picture.getPixel((x * (picture.width - 1)).toInt(), (y * (picture.height - 1)).toInt())

    private fun isWhite(color: Int) = color == android.graphics.Color.WHITE

    /** Puts the highlighter down at the end of the first line of text and drags it to the second, without lifting. */
    private fun dragDownTheText() {
        paper().performTouchInput {
            down(Offset(width * 0.8f, height * 0.25f))
            moveTo(Offset(width * 0.5f, height * 0.45f))
            moveTo(Offset(width * 0.2f, height * 0.65f))
        }
    }

    @Test
    fun whileTheTextHighlighterIsDraggedTheTextItWouldMarkIsShownAndNotTheStraightWay() {
        show(Tool.TEXT_HIGHLIGHTER)

        dragDownTheText()
        val shown = picture()

        assertFalse("the end of the first line is marked", isWhite(at(shown, 0.7f, 0.25f)))
        assertFalse("the beginning of the second line is marked", isWhite(at(shown, 0.3f, 0.65f)))
        assertTrue("nothing along the straight way between", isWhite(at(shown, 0.5f, 0.45f)))
        assertTrue("nothing before the text on the second line", isWhite(at(shown, 0.7f, 0.65f)))
        assertEquals("looked up from where it landed", 0.8f, askedAlong.last().first().x, NEAR)
        assertEquals("to where it is", 0.2f, askedAlong.last().last().x, NEAR)
    }

    @Test
    fun whatIsShownStaysWhenTheHighlighterLiftsUntilTheMarkIsKept() {
        show(Tool.TEXT_HIGHLIGHTER)
        dragDownTheText()
        compose.waitForIdle()

        paper().performTouchInput { up() }

        assertEquals("the text is asked to be marked", 1, marked.size)
        assertFalse("still shown, so nothing blinks", isWhite(at(picture(), 0.7f, 0.25f)))

        waiting = listOf(PageAnnotation.Highlight(page, listOf(text.last()), InkColor(MARK)))
        val kept = picture()
        assertTrue("what was shown gave way to what was kept", isWhite(at(kept, 0.7f, 0.25f)))
        assertFalse(isWhite(at(kept, 0.3f, 0.65f)))
    }

    @Test
    fun whereTheLineRunsOverNoTextNothingIsShownAndWhatWasShownGoesWhenTheNextLineBegins() {
        show(Tool.TEXT_HIGHLIGHTER)
        dragDownTheText()
        paper().performTouchInput { up() }
        assertFalse(isWhite(at(picture(), 0.7f, 0.25f)))

        found = emptyList()
        dragDownTheText()

        val shown = picture()
        assertTrue(isWhite(at(shown, 0.7f, 0.25f)))
        assertTrue(isWhite(at(shown, 0.3f, 0.65f)))
    }

    @Test
    fun withAnotherToolNoTextIsLookedUp() {
        show(Tool.ERASER)

        dragDownTheText()
        compose.waitForIdle()

        assertTrue(askedAlong.isEmpty())
    }

    @Test
    fun theBoxAroundABroadLineThatIsPickedGoesRoundItsWholeThickness() {
        // A level band a fifth of the page thick: its middle runs at half the page's height.
        val band = Stroke(listOf(PagePoint(0.3f, 0.5f), PagePoint(0.7f, 0.5f)), InkColor(GREY), 0.2f, PenKind.PEN)
        show(Tool.SELECT, Selection(page, listOf(PageAnnotation.Ink(page, band))))

        val shown = picture()

        assertTrue("the box's top lies above the band", isBlueAlong(shown, 0.4f))
        assertTrue("and its bottom below it", isBlueAlong(shown, 0.6f))
        assertFalse("no side of the box runs along the band's middle", isBlueAlong(shown, 0.5f))
    }

    /** Whether any of the box's dashes lies on the row [y] down the picture, between the box's two upright sides. */
    private fun isBlueAlong(picture: Bitmap, y: Float): Boolean = (0..STEPS).any { step ->
        val color = at(picture, 0.3f + 0.4f * step / STEPS, y)
        android.graphics.Color.blue(color) > 180 && android.graphics.Color.red(color) < 90
    }

    private companion object {
        const val SIDE = 200
        const val PAPER = "paper"
        const val NEAR = 0.02f
        const val STEPS = 80
        const val MARK = 0x59FFEB3B
        const val GREY = 0xFF9E9E9E.toInt()
    }
}
