package com.irochi.simplebookreader.engine.ink

import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LowLatencyInkTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val strokes = mutableListOf<DrawnStroke>()
    private var clock = 100_000L
    private val guard = PalmGuard(now = { clock })
    private val pen = WetBrush(0xFF1A1A1A.toInt(), widthPx = 6f, seeThrough = false)

    private fun show(brush: WetBrush) {
        compose.setContent { LowLatencyInk(brush, Modifier.size(300.dp).testTag("ink"), guard) { strokes += it } }
        compose.waitForIdle()
    }

    private fun waitForStrokes(count: Int) = compose.waitUntil(TIMEOUT_MILLIS) { strokes.size >= count }

    private fun fingerLine(from: Offset, to: Offset) =
        compose.onNodeWithTag("ink").performTouchInput { swipe(from, to) }

    /** Draws with a real pen's kind of touch, pressing as hard as [pressures] says along the way. */
    private fun penLine(from: Offset, to: Offset, pressures: List<Float>) {
        // Handed straight to the app's window, as the system would after deciding the touch is the app's.
        val corner = compose.onNodeWithTag("ink").fetchSemanticsNode().positionInWindow
        val window = compose.activity.window.decorView
        val started = SystemClock.uptimeMillis()
        fun send(action: Int, step: Int) {
            val along = step.toFloat() / (pressures.size - 1)
            val coords = MotionEvent.PointerCoords().apply {
                x = corner.x + from.x + (to.x - from.x) * along
                y = corner.y + from.y + (to.y - from.y) * along
                pressure = pressures[step]
                size = 1f
            }
            val properties = MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_STYLUS
            }
            val event = MotionEvent.obtain(
                started, started + step * STEP_MILLIS, action, 1, arrayOf(properties), arrayOf(coords),
                0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_STYLUS, 0,
            )
            compose.runOnUiThread { window.dispatchTouchEvent(event) }
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, 0)
        (1 until pressures.size).forEach { send(MotionEvent.ACTION_MOVE, it) }
        send(MotionEvent.ACTION_UP, pressures.size - 1)
        compose.waitForIdle()
    }

    private val lightToHard = listOf(0.1f, 0.2f, 0.4f, 0.6f, 0.8f, 0.95f)

    @Test
    fun aLineIsReportedFromWhereThePenLandsToWhereItLifts() {
        show(pen)

        fingerLine(Offset(20f, 30f), Offset(200f, 120f))
        waitForStrokes(1)

        val line = strokes.single().spots
        assertTrue("several spots along the way: ${line.size}", line.size > 2)
        assertEquals(20f, line.first().x, 2f)
        assertEquals(30f, line.first().y, 2f)
        // The line is the touches themselves, so it ends where the pen lifted and not a little past it.
        assertEquals(200f, line.last().x, 2f)
        assertEquals(120f, line.last().y, 2f)
    }

    @Test
    fun theLineIsThereTheMomentThePenLiftsWithNothingToWaitFor() {
        show(pen.copy(pressure = true))

        penLine(Offset(20f, 40f), Offset(220f, 40f), lightToHard)

        // Not waited for: a line that came later was lost when the page was turned meanwhile.
        assertEquals(1, strokes.size)
        assertEquals(220f, strokes.single().spots.last().x, 2f)
        assertEquals(lightToHard.size, strokes.single().spots.size)
    }

    @Test
    fun eachStrokeIsReportedOnItsOwnAndASeeThroughBrushWorksTheSame() {
        show(WetBrush(0x59FFEB3B, widthPx = 40f, seeThrough = true))

        fingerLine(Offset(10f, 10f), Offset(100f, 10f))
        waitForStrokes(1)
        fingerLine(Offset(10f, 80f), Offset(100f, 80f))
        waitForStrokes(2)

        assertEquals(10f, strokes[0].spots.first().y, 2f)
        assertEquals(80f, strokes[1].spots.first().y, 2f)
    }

    @Test
    fun aBrushThinnerThanTheLineCanBeIsStillDrawn() {
        show(WetBrush(0xFF000000.toInt(), widthPx = 0f, seeThrough = false))

        fingerLine(Offset(10f, 10f), Offset(100f, 100f))
        waitForStrokes(1)

        assertTrue(strokes.single().spots.size > 1)
    }

    @Test
    fun aPenThatPressesHarderAlongTheWayIsReportedWithItsPressure() {
        show(pen.copy(pressure = true))

        penLine(Offset(20f, 40f), Offset(220f, 40f), lightToHard)
        waitForStrokes(1)

        val line = strokes.single()
        assertEquals("a pressure for every spot", line.spots.size, line.pressures.size)
        assertTrue("light at the start: ${line.pressures.first()}", line.pressures.first() < 0.3f)
        assertTrue("hard at the end: ${line.pressures.last()}", line.pressures.last() > 0.7f)
        assertEquals(20f, line.spots.first().x, 2f)
    }

    @Test
    fun whenOnlyThePenMayDrawAFingerDrawsNothingEvenBeforeThePenWasEverUsed() {
        show(pen.copy(penOnly = true))

        fingerLine(Offset(20f, 150f), Offset(200f, 150f))
        compose.waitForIdle()
        assertEquals("a hand rested on the page before the pen came", 0, strokes.size)

        penLine(Offset(20f, 40f), Offset(220f, 40f), lightToHard)
        assertEquals(1, strokes.size)

        clock += 60_000
        fingerLine(Offset(20f, 200f), Offset(200f, 200f))
        compose.waitForIdle()
        assertEquals("however long ago the pen was used", 1, strokes.size)
    }

    @Test
    fun aFingerAndABrushThatDoesNotAskGiveNoPressure() {
        show(pen.copy(pressure = true))
        fingerLine(Offset(20f, 30f), Offset(200f, 30f))
        waitForStrokes(1)
        assertTrue("a finger cannot tell how hard it presses", strokes.single().pressures.isEmpty())
    }

    @Test
    fun aPenWithABrushThatDoesNotAskGivesNoPressure() {
        show(pen)
        penLine(Offset(20f, 40f), Offset(220f, 40f), lightToHard)
        waitForStrokes(1)
        assertTrue(strokes.single().pressures.isEmpty())
    }

    @Test
    fun whileThePenIsInUseATouchOfTheHandDrawsNothingAndLaterAFingerDrawsAgain() {
        show(pen)
        penLine(Offset(20f, 40f), Offset(220f, 40f), lightToHard)
        waitForStrokes(1)

        clock += 1_000
        fingerLine(Offset(20f, 150f), Offset(200f, 150f))
        compose.waitForIdle()
        Thread.sleep(SETTLE_MILLIS)
        assertEquals("the hand holding the pen touched the page: nothing is drawn", 1, strokes.size)

        clock += 10_000
        fingerLine(Offset(20f, 200f), Offset(200f, 200f))
        waitForStrokes(2)
        assertEquals(200f, strokes[1].spots.first().y, 2f)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
        const val STEP_MILLIS = 16L
        const val SETTLE_MILLIS = 1_500L
    }
}
