package com.irochi.simplebookreader.app

import android.graphics.Rect
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.IntSize
import androidx.core.view.ViewCompat
import com.irochi.simplebookreader.app.common.AppTheme
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.common.ThemeChoice
import com.irochi.simplebookreader.app.common.ThemeMenu
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A pen the reader keeps from going back does not go back by a swipe from the side; a finger does. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class PenKeptFromGoingBackTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var screen: View
    private var wentBack = 0
    private var refused by mutableStateOf(true)
    private var clock = 0L

    private fun show() {
        compose.setContent {
            screen = LocalView.current
            PenKeptFromGoingBack(refused) {
                // Stands in for a book, which goes back to the library.
                BackHandler { wentBack += 1 }
                Box(Modifier.fillMaxSize())
            }
        }
        compose.waitForIdle()
    }

    private fun touch(action: Int, at: Offset, toolType: Int) {
        clock += 10
        val pointer = MotionEvent.PointerProperties().apply {
            id = 0
            this.toolType = toolType
        }
        val place = MotionEvent.PointerCoords().apply {
            x = at.x
            y = at.y
            pressure = 0.5f
            size = 0.1f
        }
        val finger = toolType == MotionEvent.TOOL_TYPE_FINGER
        val source = if (finger) InputDevice.SOURCE_TOUCHSCREEN else InputDevice.SOURCE_STYLUS
        val pointers = arrayOf(pointer)
        val event = MotionEvent.obtain(0L, clock, action, 1, pointers, arrayOf(place), 0, 0, 1f, 1f, 0, 0, source, 0)
        compose.runOnUiThread { screen.dispatchTouchEvent(event) }
        compose.waitForIdle()
    }

    private fun goBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun sides(): List<Rect> = ViewCompat.getSystemGestureExclusionRects(screen)

    @Test
    fun whileThePenIsOnTheScreenTheSidesBesideItAreKeptAndGoingBackIsNotActedOn() {
        show()
        assertTrue("nothing is kept while no pen is here", sides().isEmpty())

        touch(MotionEvent.ACTION_DOWN, Offset(30f, 600f), MotionEvent.TOOL_TYPE_STYLUS)

        val kept = sides()
        assertEquals("the left side and the right", 2, kept.size)
        assertEquals(0, kept[0].left)
        assertEquals(screen.width, kept[1].right)
        assertTrue("beside the pen: $kept", kept.all { 600 in it.top..it.bottom })
        goBack()
        assertEquals("the pen went nowhere", 0, wentBack)

        touch(MotionEvent.ACTION_UP, Offset(30f, 600f), MotionEvent.TOOL_TYPE_STYLUS)
        goBack()
        assertEquals("nor does it the moment after it has lifted", 0, wentBack)
    }

    @Test
    fun aFingerGoesBackAsItAlwaysDid() {
        show()

        touch(MotionEvent.ACTION_DOWN, Offset(30f, 600f), MotionEvent.TOOL_TYPE_FINGER)

        assertTrue("no side is kept from a finger", sides().isEmpty())
        goBack()
        assertEquals(1, wentBack)
    }

    @Test
    fun whereThePenIsNotKeptFromGoingBackItGoesBack() {
        refused = false
        show()

        touch(MotionEvent.ACTION_DOWN, Offset(30f, 600f), MotionEvent.TOOL_TYPE_STYLUS)

        assertTrue(sides().isEmpty())
        goBack()
        assertEquals(1, wentBack)
    }

    @Test
    fun aPenThatHasLeftIsHereAMomentLongerAndThenForgotten() {
        var now = 0L
        val pen = PenNearby { now }
        assertNull(pen.at)
        assertFalse(pen.stillHere())

        pen.saw(Offset(10f, 20f), leaving = false)
        now += 2_900
        assertTrue("a pen held still over the screen is here", pen.stillHere())
        assertEquals(Offset(10f, 20f), pen.at)
        now += 200
        assertFalse("one that has said nothing for long is forgotten", pen.stillHere())
        assertNull(pen.at)

        pen.saw(Offset(10f, 20f), leaving = true)
        now += 600
        assertTrue("the going back its swipe asked for is yet to come", pen.stillHere())
        now += 200
        assertFalse(pen.stillHere())
    }

    @Test
    fun theStretchKeptIsBesideThePenWithinTheScreenAndNoTallerThanGranted() {
        val stretch = Stretch(tall = 400, inward = 96)
        val area = IntSize(1600, 2400)

        assertTrue(stretch.besideThePen(null, area).isEmpty())
        assertTrue(stretch.besideThePen(500f, IntSize.Zero).isEmpty())

        val middle = stretch.besideThePen(1_210f, area)
        assertEquals(listOf(Rect(0, 1_025, 96, 1_425), Rect(1_504, 1_025, 1_600, 1_425)), middle)
        assertEquals("a small move of the pen moves nothing", middle, stretch.besideThePen(1_240f, area))
        assertEquals(stretch.stepOf(1_210f), stretch.stepOf(1_240f))

        assertEquals("at the top it stays on the screen", 0, stretch.besideThePen(10f, area).first().top)
        val low = stretch.besideThePen(2_390f, area).first()
        assertEquals(2_400, low.bottom)
        assertEquals(400, low.height())
    }

    @Test
    fun theSettingsKeepThePenFromGoingBackAndLetItAgain() {
        val pens = InMemoryPens()
        var kept: Boolean? = null
        compose.setContent {
            AppTheme(ThemeChoice(ReaderTheme.SYSTEM) {}) {
                WithPenChoice(pens) {
                    kept = LocalPenChoice.current?.chosen?.contains(PenHabit.KEPT_FROM_GOING_BACK)
                    ThemeMenu()
                }
            }
        }
        val label = compose.activity.getString(R.string.pen_kept_from_back)
        assertEquals(false, kept)

        compose.onNodeWithTag(BookTags.THEME).performClick()
        compose.onNodeWithTag(BookTags.settingsTab("pen")).performClick()
        compose.onNodeWithText(label).performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(pens.kept.value.penGoesBack)
        assertEquals(true, kept)
        assertTrue("turning pages is another choice", pens.kept.value.penTurns)

        compose.onNodeWithTag(BookTags.THEME).performClick()
        compose.onNodeWithTag(BookTags.settingsTab("pen")).performClick()
        compose.onNodeWithText(label).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(Pens(), pens.kept.value)
    }
}
