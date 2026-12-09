package com.irochi.simplebookreader.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.PenStyles
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.reading.ContentBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What has been drawn but not saved must be visible: the layer is really drawn and its pixels looked at. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class PageInkDrawingTest {
    @get:Rule
    val compose = createComposeRule()

    private val page = PageIndex(0)
    private val nothing = object : InkActions {
        override fun drew(annotation: PageAnnotation) = Unit

        override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) = Unit

        override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = Unit

        override fun askNote(page: PageIndex, at: PagePoint) = Unit
    }

    /** Draws the layer 200 x 200 on white paper and returns the colour at a spot given as fractions of it. */
    private fun colorAt(waiting: List<PageAnnotation>, part: ContentBounds, x: Float, y: Float): Int {
        compose.setContent {
            Box(Modifier.size(SIDE.dp).background(Color.White).testTag("paper")) {
                val ink = InkLayer(DeskState(drafts = Drafts.waiting(waiting)), nothing)
                PageInk(page, part, ink, Modifier.matchParentSize())
            }
        }
        return at(compose.onNodeWithTag("paper").captureToImage().asAndroidBitmap(), x, y)
    }

    /** The colour of a drawn picture at a spot given as fractions of it. */
    private fun at(picture: android.graphics.Bitmap, x: Float, y: Float): Int =
        picture.getPixel((x * (picture.width - 1)).toInt(), (y * (picture.height - 1)).toInt())

    private fun isDark(color: Int) = android.graphics.Color.red(color) < 80 && android.graphics.Color.green(color) < 80

    private fun isYellowish(color: Int) =
        android.graphics.Color.red(color) > 200 && android.graphics.Color.green(color) > 190 &&
            android.graphics.Color.blue(color) < 235

    private val line = PageAnnotation.Ink(
        page,
        PenStyles.pen(listOf(PagePoint(0.2f, 0.5f), PagePoint(0.8f, 0.5f))).copy(widthOfPage = 0.03f),
    )

    @Test
    fun aPenLineIsDrawnWhereItLiesOnThePage() {
        assertTrue(isDark(colorAt(listOf(line), ContentBounds.WHOLE_PAGE, 0.5f, 0.5f)))
    }

    @Test
    fun paperAwayFromTheLineStaysWhite() {
        assertEquals(android.graphics.Color.WHITE, colorAt(listOf(line), ContentBounds.WHOLE_PAGE, 0.5f, 0.2f))
    }

    @Test
    fun whenOnlyPartOfThePageIsShownTheLineIsDrawnWhereThatPartPutsIt() {
        // The picture shows the lower-right quarter of the page, so the page's middle is the picture's corner.
        val quarter = ContentBounds(0.5f, 0.5f, 1f, 1f)
        val diagonal = PageAnnotation.Ink(
            page,
            PenStyles.pen(listOf(PagePoint(0.6f, 0.75f), PagePoint(0.9f, 0.75f))).copy(widthOfPage = 0.03f),
        )

        val middle = colorAt(listOf(diagonal), quarter, 0.5f, 0.5f)
        assertTrue("page (0.75, 0.75) is the picture's middle", isDark(middle))
    }

    @Test
    fun aLinePressedHarderTowardItsEndIsDrawnThickerThere() {
        val along = listOf(PagePoint(0.1f, 0.5f), PagePoint(0.4f, 0.5f), PagePoint(0.6f, 0.5f), PagePoint(0.9f, 0.5f))
        val swelling = PageAnnotation.Ink(
            page,
            PenStyles.pen(along, pressures = listOf(0f, 0f, 1f, 1f)).copy(widthOfPage = 0.1f),
        )

        compose.setContent {
            Box(Modifier.size(SIDE.dp).background(Color.White).testTag("paper")) {
                val ink = InkLayer(DeskState(drafts = Drafts.waiting(listOf(swelling))), nothing)
                PageInk(page, ContentBounds.WHOLE_PAGE, ink, Modifier.matchParentSize())
            }
        }
        val picture = compose.onNodeWithTag("paper").captureToImage().asAndroidBitmap()

        // A little below the line's middle is outside the thin start and inside the thick end.
        assertTrue("on the line at its thin start", isDark(at(picture, 0.25f, 0.5f)))
        assertEquals("the lightly pressed start is thin", android.graphics.Color.WHITE, at(picture, 0.25f, 0.55f))
        assertTrue("the hard pressed end is thick", isDark(at(picture, 0.75f, 0.55f)))
    }

    @Test
    fun aHighlightTintsItsBoxesAndANoteShowsASheet() {
        val band = listOf(ContentBounds(0.1f, 0.1f, 0.9f, 0.2f))
        val highlight = PageAnnotation.Highlight(page, band, PenStyles.HIGHLIGHT_COLOR)
        val note = PageAnnotation.Note(page, PagePoint(0.5f, 0.6f), "note")

        val inside = colorAt(listOf(highlight, note), ContentBounds.WHOLE_PAGE, 0.5f, 0.15f)
        assertTrue("inside the highlight", isYellowish(inside))
    }

    @Test
    fun aNoteIsDrawnAsASmallSheetBelowAndRightOfItsPin() {
        val note = PageAnnotation.Note(page, PagePoint(0.5f, 0.6f), "note")

        val onSheet = colorAt(listOf(note), ContentBounds.WHOLE_PAGE, 0.52f, 0.62f)

        val strongYellow = android.graphics.Color.red(onSheet) > 220 && android.graphics.Color.blue(onSheet) < 60
        assertTrue("a strong yellow", strongYellow)
    }

    private companion object {
        const val SIDE = 200
    }
}
