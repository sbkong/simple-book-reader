package com.irochi.simplebookreader.app

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.COMES
import com.irochi.simplebookreader.app.annotate.LESS
import com.irochi.simplebookreader.app.annotate.MORE
import com.irochi.simplebookreader.app.annotate.Numbers
import com.irochi.simplebookreader.app.annotate.Run
import com.irochi.simplebookreader.app.annotate.SizeSlider
import com.irochi.simplebookreader.app.annotate.Sliding
import com.irochi.simplebookreader.app.annotate.stepped
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The app's one slider, as the settings use it: through numbers of its own, a step of its own at
 * either end, and telling every move of its thumb so that what it sets is seen following it.
 */
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class OneSliderTest {
    @get:Rule
    val compose = createComposeRule()

    private var size by mutableStateOf(360)
    private val told = mutableListOf<Int>()

    private fun show(live: Boolean, comes: Int? = null) {
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(300.dp)) {
                    val through = Numbers(240..640, step = 20, live = live, comes = comes)
                    val sliding = Sliding(R.string.slider_size, TRACK, through = through)
                    SizeSlider(size, sliding) {
                        told += it
                        size = it
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun track() = compose.onNodeWithTag(TRACK)

    @Test
    fun aLiveSliderTellsEveryMoveOfItsThumbWhileTheFingerIsStillDown() {
        show(live = true)

        track().performTouchInput {
            down(Offset(width * 0.5f, height / 2f))
            moveTo(Offset(width * 0.7f, height / 2f))
            moveTo(Offset(width * 0.9f, height / 2f))
        }
        compose.waitForIdle()

        assertEquals("the touch and each of the two moves: $told", 3, told.size)
        assertTrue("further along each time: $told", told == told.sorted() && told.first() < told.last())
        assertTrue("and all within its numbers: $told", told.all { it in 240..640 })
        assertEquals("what it sets is where the thumb is", told.last(), size)
        track().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals("letting go tells nothing more", 3, told.size)
    }

    @Test
    fun aSliderThatIsNotLiveTellsOnlyWhereTheFingerLetsGo() {
        show(live = false)

        track().performTouchInput {
            down(Offset(width * 0.5f, height / 2f))
            moveTo(Offset(width * 0.9f, height / 2f))
        }
        compose.waitForIdle()
        assertEquals(emptyList<Int>(), told)

        track().performTouchInput { up() }
        compose.waitForIdle()
        assertEquals(1, told.size)
        assertTrue("${told.single()}", told.single() in 580..640)
    }

    @Test
    fun theSignsAtItsEndsTakeItAStepOfItsOwnAndNeverPastItsNumbers() {
        size = 630
        show(live = true)

        compose.onNodeWithTag(TRACK + MORE).performClick()
        compose.waitForIdle()
        assertEquals("one step would pass the most: it stops there", 640, size)

        compose.onNodeWithTag(TRACK + LESS).performClick()
        compose.waitForIdle()
        assertEquals(620, size)
        assertEquals(640, stepped(630, 20, 240..640))
        assertEquals(240, stepped(250, -20, 240..640))
        assertEquals(380, stepped(360, 20, 240..640))
    }

    @Test
    fun theThumbIsTakenHoldOfAnywhereInABandWiderThanItself() {
        show(live = true)
        val band = track().fetchSemanticsNode().size

        assertEquals("the band is 44 across, the thumb 29", 44, band.height)
        track().performTouchInput {
            down(Offset(width * 0.8f, 2f))
            up()
        }
        compose.waitForIdle()
        assertTrue("a touch at the band's very edge, clear of the thumb, moves it: $told", told.single() > 500)
    }

    @Test
    fun aScreenReaderSetsItToANumberOfItsOwn() {
        show(live = true)

        track().performSemanticsAction(SemanticsActions.SetProgress) { set -> assertTrue(set(500f)) }
        compose.waitForIdle()
        assertEquals(500, size)
        track().performSemanticsAction(SemanticsActions.SetProgress) { set -> assertTrue(set(9999f)) }
        compose.waitForIdle()
        assertEquals("no further than its most", 640, size)
    }

    @Test
    fun aThumbRunsThroughTheSlidersOwnNumbers() {
        val lying = Run(length = 429f, thumb = 29f, upright = false, numbers = 240..640)

        assertEquals(240, lying.valueAt(Offset(0f, 10f)))
        assertEquals(240, lying.valueAt(Offset(14.5f, 10f)))
        assertEquals(440, lying.valueAt(Offset(214.5f, 10f)))
        assertEquals(640, lying.valueAt(Offset(414.5f, 10f)))
        assertEquals(IntOffset(0, 0), lying.placeOf(240))
        assertEquals(IntOffset(200, 0), lying.placeOf(440))
        assertEquals(IntOffset(400, 0), lying.placeOf(640))
    }

    @Test
    fun slidingTheThumbDoesNotScrollWhatTheSliderLiesIn() {
        val scroll = ScrollState(0)
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(300.dp).height(200.dp).verticalScroll(scroll)) {
                    Box(Modifier.height(60.dp))
                    val sliding = Sliding(R.string.slider_size, TRACK, through = Numbers(240..640, 20, live = true))
                    SizeSlider(size, sliding) { size = it }
                    Box(Modifier.height(600.dp))
                }
            }
        }
        compose.waitForIdle()

        // A finger on the thumb seldom goes straight along the track: this one also climbs.
        track().performTouchInput {
            down(Offset(width * 0.3f, height / 2f))
            moveBy(Offset(30f, -40f))
            moveBy(Offset(30f, -40f))
            up()
        }
        compose.waitForIdle()

        assertEquals("what the slider lies in stayed where it was", 0, scroll.value)
        assertTrue("and the thumb went along: $size", size > 440)
    }

    @Test
    fun whereTheSliderComesIsMarkedOnItsTrackUntilTheThumbIsThere() {
        size = 500
        show(live = true, comes = 360)

        val mark = compose.onNodeWithTag(TRACK + COMES).fetchSemanticsNode()
        val band = track().fetchSemanticsNode()
        val there = Run(band.size.width.toFloat(), 29f, upright = false, numbers = 240..640).placeOf(360)
        assertEquals("where the thumb stands at 360", band.boundsInRoot.left + there.x, mark.boundsInRoot.left, 0.5f)
        assertEquals("as large as the thumb", 29, mark.size.width)

        size = 360
        compose.waitForIdle()
        compose.onNodeWithTag(TRACK + COMES).assertDoesNotExist()
    }

    @Test
    fun aSliderThatComesAtNoNumberOfItsOwnHasNoMark() {
        show(live = true)

        compose.onNodeWithTag(TRACK + COMES).assertDoesNotExist()
    }

    @Test
    fun aThumbLetGoBesideTheMarkStaysUnderTheFingerAndIsNotDrawnToWhereTheSliderComes() {
        size = 500
        show(live = true, comes = 360)
        val mark = compose.onNodeWithTag(TRACK + COMES).fetchSemanticsNode().boundsInRoot
        val band = track().fetchSemanticsNode()
        val beside = mark.center.x - band.boundsInRoot.left + 2f

        track().performTouchInput {
            down(Offset(beside, height / 2f))
            up()
        }
        compose.waitForIdle()

        val under = Run(band.size.width.toFloat(), 29f, upright = false, numbers = 240..640).valueAt(Offset(beside, 0f))
        assertTrue("two pixels on from the mark is some numbers on from 360: $under", under in 361..370)
        assertEquals("$told", under, size)
        compose.onNodeWithTag(TRACK + COMES).assertExists()
    }

    @Test
    fun theSignsTakeANumberBetweenTwoStepsToTheNextStepSoThatWhereTheSliderComesIsReached() {
        size = 367
        show(live = true, comes = 360)

        compose.onNodeWithTag(TRACK + LESS).performClick()
        compose.waitForIdle()
        assertEquals("down to the step below, not a whole step down to 347", 360, size)
        compose.onNodeWithTag(TRACK + COMES).assertDoesNotExist()

        size = 367
        compose.waitForIdle()
        compose.onNodeWithTag(TRACK + MORE).performClick()
        compose.waitForIdle()
        assertEquals(380, size)
    }

    @Test
    fun theStepsOfASliderAreCountedFromItsLeastNumber() {
        val sizes = Numbers(240..640, step = 20)
        assertEquals(380, sizes.next(360, up = true))
        assertEquals(340, sizes.next(360, up = false))
        assertEquals(380, sizes.next(361, up = true))
        assertEquals(360, sizes.next(379, up = false))
        assertEquals("never past the most", 640, sizes.next(635, up = true))
        assertEquals(640, sizes.next(640, up = true))
        assertEquals("nor below the least", 240, sizes.next(240, up = false))

        val strengths = Numbers(20..100, step = 5)
        assertEquals(65, strengths.next(63, up = true))
        assertEquals(60, strengths.next(63, up = false))

        val pen = Numbers(1..100)
        assertEquals("a step of one is one more or one less", 8 to 6, pen.next(7, up = true) to pen.next(7, up = false))
    }

    private companion object {
        const val TRACK = "one-slider"
    }
}
