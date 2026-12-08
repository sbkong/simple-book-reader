package com.irochi.simplebookreader.engine.ink

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
    val compose = createComposeRule()

    private val strokes = mutableListOf<List<Offset>>()

    private fun show(brush: WetBrush) {
        compose.setContent { LowLatencyInk(brush, Modifier.size(300.dp).testTag("ink")) { strokes += it } }
    }

    private fun waitForStrokes(count: Int) = compose.waitUntil(TIMEOUT_MILLIS) { strokes.size >= count }

    @Test
    fun aLineIsReportedFromWhereThePenLandsToWhereItLifts() {
        show(WetBrush(0xFF1A1A1A.toInt(), widthPx = 6f, seeThrough = false))

        compose.onNodeWithTag("ink").performTouchInput { swipe(Offset(20f, 30f), Offset(200f, 120f)) }
        waitForStrokes(1)

        val line = strokes.single()
        assertTrue("several spots along the way: ${line.size}", line.size > 2)
        assertEquals(20f, line.first().x, 2f)
        assertEquals(30f, line.first().y, 2f)
        // The line may run a little past where the pen lifted: about one run in five ended up to
        // 15 pixels further along with these injected touches. It is recorded in issues.md.
        assertEquals(200f, line.last().x, OVERSHOOT)
        assertEquals(120f, line.last().y, OVERSHOOT)
    }

    @Test
    fun eachStrokeIsReportedOnItsOwnAndASeeThroughBrushWorksTheSame() {
        show(WetBrush(0x59FFEB3B, widthPx = 40f, seeThrough = true))

        compose.onNodeWithTag("ink").performTouchInput { swipe(Offset(10f, 10f), Offset(100f, 10f)) }
        waitForStrokes(1)
        compose.onNodeWithTag("ink").performTouchInput { swipe(Offset(10f, 80f), Offset(100f, 80f)) }
        waitForStrokes(2)

        assertEquals(10f, strokes[0].first().y, 2f)
        assertEquals(80f, strokes[1].first().y, 2f)
    }

    @Test
    fun aBrushThinnerThanTheLineCanBeIsStillDrawn() {
        show(WetBrush(0xFF000000.toInt(), widthPx = 0f, seeThrough = false))

        compose.onNodeWithTag("ink").performTouchInput { swipe(Offset(10f, 10f), Offset(100f, 100f)) }
        waitForStrokes(1)

        assertTrue(strokes.single().size > 1)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
        const val OVERSHOOT = 20f
    }
}
