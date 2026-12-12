package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.DRAW
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.LyingPen
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.annotate.Palette
import com.irochi.simplebookreader.app.annotate.PalettePages
import com.irochi.simplebookreader.app.annotate.PenPicture
import com.irochi.simplebookreader.app.annotate.PenShown
import com.irochi.simplebookreader.app.annotate.RISE
import com.irochi.simplebookreader.app.annotate.SizeSlider
import com.irochi.simplebookreader.app.annotate.Sliding
import com.irochi.simplebookreader.app.annotate.StillInk
import com.irochi.simplebookreader.app.annotate.Way
import com.irochi.simplebookreader.app.annotate.Ways
import com.irochi.simplebookreader.app.annotate.drawLineOf
import com.irochi.simplebookreader.app.annotate.slantOf
import com.irochi.simplebookreader.app.annotate.tickOn
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.Palettes
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.PenLine
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** What the pens, their lines and the parts of their panels look like, drawn for real and looked at. */
@Config(qualifiers = "w800dp-h1200dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class NotesLookDrawingTest {
    @get:Rule
    val compose = createComposeRule()

    private val orange = Color(0xFFF57C00)
    private val page = PageIndex(0)

    private fun picture(tag: String): Bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()

    private fun red(color: Int) = android.graphics.Color.red(color)

    private fun green(color: Int) = android.graphics.Color.green(color)

    private fun blue(color: Int) = android.graphics.Color.blue(color)

    /** Orange, and orange shaded a little darker or lighter as a round barrel is. */
    private fun isOrange(color: Int) = red(color) > 180 && green(color) in 80..170 && blue(color) < 80

    private fun isDark(color: Int) = red(color) < 110 && green(color) < 110 && blue(color) < 110

    private fun count(picture: Bitmap, rows: IntRange = 0 until picture.height, wanted: (Int) -> Boolean): Int =
        rows.sumOf { y -> (0 until picture.width).count { x -> wanted(picture.getPixel(x, y)) } }

    /** How many separate runs of [wanted] colour there are along the row [y] of the picture. */
    private fun runsAlong(picture: Bitmap, y: Int, wanted: (Int) -> Boolean): Int =
        (0 until picture.width).count { x ->
            wanted(picture.getPixel(x, y)) && (x == 0 || !wanted(picture.getPixel(x - 1, y)))
        }

    private var penInUse by mutableStateOf<PenKind?>(null)

    /** Every pen standing in a row, far enough apart for the line at a tip; [penInUse] says which is in use. */
    private fun pens() {
        compose.setContent {
            Row(Modifier.background(Color.White)) {
                PenKind.entries.forEach { kind ->
                    Box(Modifier.padding(end = 40.dp).testTag("pen-$kind")) {
                        PenPicture(PenShown(kind, orange, kind == penInUse)) {}
                    }
                }
            }
        }
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy((RISE + DRAW + 100).toLong())
        compose.waitForIdle()
    }

    @Test
    fun aPenAtRestShowsItsColourOnlyInABandAndThePenInUseIsColouredAllTheWayDown() {
        pens()
        val resting = PenKind.entries.associateWith { count(picture("pen-$it"), wanted = ::isOrange) }
        penInUse = PenKind.BALLPOINT
        settle()
        val inUse = count(picture("pen-${PenKind.BALLPOINT}"), wanted = ::isOrange)

        PenKind.entries.forEach { assertTrue("$it at rest still shows its colour", resting.getValue(it) > 20) }
        assertTrue("$inUse against ${resting[PenKind.BALLPOINT]}", inUse > resting.getValue(PenKind.BALLPOINT) * 2)
    }

    @Test
    fun thePenInUseStandsHigherThanAPenAtRestAndHasALineAtItsTip() {
        penInUse = PenKind.BRUSH
        pens()
        settle()

        fun top(kind: PenKind): Int {
            val drawn = picture("pen-$kind")
            return (0 until drawn.height).first { y -> (0 until drawn.width).any { x -> drawn.getPixel(x, y) != -1 } }
        }
        assertTrue("the brush's line reaches up over the pen", top(PenKind.BRUSH) + 10 < top(PenKind.PENCIL))
    }

    @Test
    fun aPenJustChosenRisesAndThenDrawsItsLineLittleByLittle() {
        var inUse by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            // Wide enough to see the line at the tip, which runs to the right of the pen.
            Box(Modifier.width(80.dp).background(Color.White).testTag("pen")) {
                PenPicture(PenShown(PenKind.CALLIGRAPHY, orange, inUse)) {}
            }
        }
        compose.mainClock.advanceTimeBy(50)
        val atRest = count(picture("pen"), wanted = ::isOrange)

        inUse = true
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy((RISE / 2).toLong())
        val rising = count(picture("pen"), wanted = ::isOrange)
        compose.mainClock.advanceTimeBy((RISE / 2 + DRAW / 2).toLong())
        val drawing = count(picture("pen"), wanted = ::isOrange)
        compose.mainClock.advanceTimeBy((DRAW + 100).toLong())
        val done = count(picture("pen"), wanted = ::isOrange)

        assertTrue("$atRest < $rising", atRest < rising)
        assertTrue("$rising < $drawing", rising < drawing)
        assertTrue("$drawing < $done: the line at the tip is still being drawn", drawing < done)

        inUse = false
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy((RISE + 100).toLong())
        assertEquals("put down, it is as it was", atRest, count(picture("pen"), wanted = ::isOrange))
    }

    @Test
    fun aLineRunningDownToTheRightIsBroadForASlantedNibAndOneRunningUpIsFine() {
        assertEquals(1f, slantOf(Offset(0f, 0f), Offset(5f, 5f)), 0.001f)
        assertEquals(0f, slantOf(Offset(0f, 0f), Offset(5f, -5f)), 0.001f)
        assertEquals(0.707f, slantOf(Offset(0f, 0f), Offset(5f, 0f)), 0.001f)
        assertEquals("a step of no length is neither", 0.5f, slantOf(Offset(2f, 2f), Offset(2f, 2f)), 0.001f)
    }

    private var onPaper by mutableStateOf(DeskState())

    private fun paper() {
        compose.setContent {
            Box(Modifier.size(300.dp).background(Color.White).testTag("paper")) {
                StillInk(page, ContentBounds.WHOLE_PAGE, onPaper, Modifier.matchParentSize())
            }
        }
    }

    private fun onPage(line: Stroke): Bitmap {
        onPaper = DeskState(drafts = Drafts.waiting(listOf(PageAnnotation.Ink(page, line))))
        compose.waitForIdle()
        return picture("paper")
    }

    private fun across(dash: PenLine?) = Stroke(
        listOf(PagePoint(0.1f, 0.5f), PagePoint(0.9f, 0.5f)), InkColor(0xFF000000.toInt()), 0.02f, PenKind.BALLPOINT,
        dash = dash,
    )

    @Test
    fun aDashedLineIsDrawnInDashesAndADottedOneInDotsWhileAWholeLineIsOneRun() {
        paper()
        assertEquals(1, runsAlong(onPage(across(null)), 150, ::isDark))

        val dashes = runsAlong(onPage(across(PenLine.DASHED)), 150, ::isDark)
        assertEquals("240 pixels in runs of 24 with 18 between", 6, dashes)

        val dots = runsAlong(onPage(across(PenLine.DOTTED)), 150, ::isDark)
        assertEquals("a dot every 15 pixels", 17, dots)
    }

    @Test
    fun eachKindOfLineHasAPictureOfItsOwnOnItsButton() {
        compose.setContent {
            Column(Modifier.background(Color.White)) {
                PenLine.entries.forEach { line ->
                    Canvas(Modifier.size(60.dp, 12.dp).testTag("line-$line")) { drawLineOf(line, Color.Black) }
                }
            }
        }

        fun runs(line: PenLine) = runsAlong(picture("line-$line"), 6, ::isDark)
        assertEquals(1, runs(PenLine.FIXED))
        assertEquals(1, runs(PenLine.VARIABLE))
        assertEquals(2, runs(PenLine.DASHED))
        assertEquals(7, runs(PenLine.DOTTED))
        val swelling = picture("line-${PenLine.VARIABLE}")
        val thickAt = { x: Int -> (0 until swelling.height).count { y -> isDark(swelling.getPixel(x, y)) } }
        assertTrue("fuller in the middle than near an end", thickAt(30) > thickAt(4))
    }

    @Test
    fun aSlidersTrackIsPlainOrShowsItsColourGrowingAndItsThumbCarriesTheNumber() {
        compose.setContent {
            Column(Modifier.width(300.dp).background(Color.White)) {
                Box(Modifier.testTag("plain")) { SizeSlider(1, Sliding(R.string.slider_size, "track-1")) {} }
                Box(Modifier.testTag("tinted")) {
                    SizeSlider(100, Sliding(R.string.slider_strength, "track-2", orange)) {}
                }
                Box(Modifier.testTag("upright")) {
                    SizeSlider(1, Sliding(R.string.slider_strength, "track-3", orange, upright = true)) {}
                }
                Box(Modifier.testTag("standing")) {
                    SizeSlider(50, Sliding(R.string.slider_size, "track-4", upright = true)) {}
                }
            }
        }

        assertEquals("a plain track has no colour", 0, count(picture("plain"), wanted = ::isOrange))
        val tinted = picture("tinted")
        val middle = tinted.height / 2
        val left = (0 until tinted.width / 2).count { isOrange(tinted.getPixel(it, middle)) }
        val right = (tinted.width / 2 until tinted.width).count { isOrange(tinted.getPixel(it, middle)) }
        assertTrue("the colour grows toward the end where it is strongest: $left < $right", left < right)
        val upright = picture("upright")
        val upper = count(upright, 0 until upright.height / 2, ::isOrange)
        val lower = count(upright, upright.height / 2 until upright.height, ::isOrange)
        assertTrue("standing on end it is strongest at the top: $upper > $lower", upper > lower)
        assertTrue("a plain track standing on end draws its dots", count(picture("standing")) { it != -1 } > 50)
        compose.onNodeWithTag("tinted").assertExists()
    }

    @Test
    fun theColourInUseIsTickedAndAColourFromElsewhereIsShownInTheRingOfTheLastButton() {
        var chosen by mutableStateOf(InkColor(0xFFFF3B30.toInt()))
        compose.setContent {
            Box(Modifier.width(300.dp).background(Color.White)) {
                PalettePages(Palette(Palettes.INK, emptyList(), chosen) {}) {}
            }
        }
        // Only the middle of a spot is looked at: its corners are the white it lies on.
        fun white(tag: String): Int {
            val spot = picture(tag)
            val middle = spot.width / 4 until spot.width * 3 / 4
            fun pale(color: Int) = minOf(red(color), green(color), blue(color)) > 170
            return middle.sumOf { y -> middle.count { x -> pale(spot.getPixel(x, y)) } }
        }

        assertTrue("a tick on the red", white(AnnotateTags.color("FF3B30")) > 3)
        assertEquals("and none on the others", 0, white(AnnotateTags.color("3399FF")))
        val among = count(picture(AnnotateTags.ANY_COLOR), wanted = ::isOrange)

        chosen = InkColor(0xFFF57C00.toInt())
        compose.waitForIdle()
        val apart = count(picture(AnnotateTags.ANY_COLOR), wanted = ::isOrange)

        assertTrue("the button is filled with the colour that is on no page: $among < $apart", apart > among + 50)
    }

    @Test
    fun aPenLyingOnTheSmallBarPointsToTheRightAndThePenInUseLiesFurtherOut() {
        compose.setContent {
            Column(Modifier.background(Color.White)) {
                LyingPen(PenShown(PenKind.PENCIL, orange, inUse = false), "resting") {}
                LyingPen(PenShown(PenKind.PENCIL, orange, inUse = true), "in-use") {}
            }
        }
        fun furthest(tag: String): Int {
            val drawn = picture(tag)
            fun orangeAt(x: Int) = (0 until drawn.height).any { y -> isOrange(drawn.getPixel(x, y)) }
            return (0 until drawn.width).last(::orangeAt)
        }

        assertTrue("the lead of a pencil is in its colour, at the right", furthest("resting") > 20)
        assertTrue("${furthest("resting")} < ${furthest("in-use")}", furthest("resting") + 8 < furthest("in-use"))
    }

    @Test
    fun theWayChosenHasABlueDotInItsRingAndTheOtherAnEmptyRing() {
        compose.setContent {
            Column(Modifier.width(300.dp).background(Color.White)) {
                Ways(
                    listOf(
                        Way(R.string.eraser_whole, "chosen", chosen = true) {},
                        Way(R.string.eraser_part, "other", chosen = false) {},
                    ),
                )
            }
        }
        fun isBlue(color: Int) = blue(color) > 200 && red(color) < 120

        assertTrue(count(picture("chosen"), wanted = ::isBlue) > 40)
        assertEquals(0, count(picture("other"), wanted = ::isBlue))
    }

    @Test
    fun aTickIsWhiteOnAColourAndDarkOnOneTooLightForWhite() {
        assertEquals(Color.White, tickOn(Color(0xFF1447FF)))
        assertEquals(Color.White, tickOn(Color(0xFFFF3B30)))
        assertEquals(Color(0xFF252525), tickOn(Color(0xFFFFF59D)))
        assertEquals(Color(0xFF252525), tickOn(Color.White))
    }
}
