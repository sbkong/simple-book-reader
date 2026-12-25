package com.irochi.simplebookreader.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.common.FloatMenu
import com.irochi.simplebookreader.app.common.Motion
import com.irochi.simplebookreader.app.common.Unfolded
import com.irochi.simplebookreader.app.common.menuPlace
import com.irochi.simplebookreader.app.common.presence
import com.irochi.simplebookreader.app.common.unfolded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Things move one way in the app: what floats comes into sight and goes out of it where it
 * stands, and what opens from something touched grows from there and folds back into it.
 */
@RunWith(RobolectricTestRunner::class)
class MotionTest {
    @get:Rule
    val compose = createComposeRule()

    private val window = IntSize(1000, 800)
    private val menu = IntSize(300, 200)

    @Test
    fun aMenuGoesUnderWhatWasTouchedAndWhereItWouldLeaveTheWindowToItsOtherSideOrOverIt() {
        val touched = IntRect(100, 50, 140, 90)
        assertEquals(IntOffset(100, 90), menuPlace(touched, window, menu))

        val byTheRightEdge = IntRect(940, 50, 980, 90)
        assertEquals("its right edge on the button's", IntOffset(680, 90), menuPlace(byTheRightEdge, window, menu))

        val atTheBottom = IntRect(100, 700, 140, 740)
        assertEquals("over the button", IntOffset(100, 500), menuPlace(atTheBottom, window, menu))

        val wide = IntSize(1200, 900)
        assertEquals("never out of the window", IntOffset(0, 0), menuPlace(touched, window, wide))
    }

    @Test
    fun whatUnfoldsGrowsFromTheMiddleOfWhatWasTouchedAsFarAsThatLiesWithinIt() {
        val fold = Unfolded({ 1f }, { 1f })
        assertEquals("until it is known, from the middle of its top", TransformOrigin(0.5f, 0f), fold.from)

        // A button 40 wide at 100, a menu 300 by 200 put under it with its left on the button's.
        fold.growsFrom(IntRect(100, 50, 140, 90), IntOffset(100, 90), menu)
        assertEquals(20f / 300, fold.from.pivotFractionX, TINY)
        assertEquals("the button is above the menu", 0f, fold.from.pivotFractionY, TINY)

        fold.growsFrom(IntRect(940, 50, 980, 90), IntOffset(680, 90), menu)
        assertEquals(280f / 300, fold.from.pivotFractionX, TINY)

        val before = fold.from
        fold.growsFrom(IntRect(0, 0, 10, 10), IntOffset.Zero, IntSize.Zero)
        assertEquals("a window not yet measured tells nothing", before, fold.from)
    }

    @Test
    fun whatUnfoldsIsThereWhileItIsOpenAndFoldsBackBeforeItGoes() {
        var open by mutableStateOf(false)
        var fold: Unfolded? = null
        compose.setContent { fold = unfolded(open) }
        compose.waitForIdle()
        assertNull("shut, it is not there", fold)

        open = true
        compose.waitForIdle()
        assertNotNull(fold)

        compose.mainClock.autoAdvance = false
        open = false
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.waitForIdle()
        assertNotNull("it folds back first", fold)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertNull("and then it is gone", fold)
    }

    @Test
    fun whatFloatsComesIntoSightAndGoesOutOfItAndIsNotThereOnceGone() {
        var shown by mutableStateOf(true)
        var seen: Float? = null
        compose.setContent { seen = presence(shown) }
        compose.waitForIdle()
        assertEquals("found shown, it is simply there", 1f, seen)

        compose.mainClock.autoAdvance = false
        shown = false
        halfway()
        val going = checkNotNull(seen)
        assertTrue("on its way out: $going", going > 0f && going < 1f)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertNull(seen)

        compose.mainClock.autoAdvance = false
        shown = true
        halfway()
        val coming = checkNotNull(seen)
        assertTrue("on its way in: $coming", coming > 0f && coming < 1f)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertEquals(1f, seen)
    }

    /** Lets what was just changed be seen, and the clock go on for less than any coming or going takes. */
    private fun halfway() {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(HALFWAY)
        compose.waitForIdle()
    }

    @Test
    fun aMenuShowsItsRowsWhileItIsOpenAndIsGoneOnceItHasFoldedAway() {
        var open by mutableStateOf(false)
        compose.setContent {
            Box(Modifier.size(40.dp)) { FloatMenu(open, { open = false }) { Text("a row") } }
        }
        compose.onNodeWithText("a row").assertDoesNotExist()

        open = true
        compose.waitForIdle()
        compose.onNodeWithText("a row").assertIsDisplayed()

        open = false
        compose.waitForIdle()
        compose.onNodeWithText("a row").assertDoesNotExist()
    }

    @Test
    fun nothingBouncesAndWhatGoesIsFasterThanWhatComes() {
        assertTrue(Motion.FOLDED > 0f && Motion.FOLDED < 1f)
        assertTrue(Motion.MIST < Motion.PICK * 2)
    }

    private companion object {
        const val TINY = 0.001f
        const val HALFWAY = 80L
    }
}
