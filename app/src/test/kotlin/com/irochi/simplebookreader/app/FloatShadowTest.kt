package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.common.FloatingButtons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.roundToInt

/**
 * What floats over a page throws its shadow the same to either side, wherever on the screen it
 * floats: a plate by the left edge does not throw it to the left, nor one by the right edge to
 * the right, as the shadow the system throws from a light over the middle of the screen does.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w800dp-h400dp-mdpi")
@RunWith(RobolectricTestRunner::class)
class FloatShadowTest {
    @get:Rule
    val compose = createComposeRule()

    /** A plate at either end of a white row as wide as the screen. */
    private fun show(): Bitmap {
        compose.setContent {
            MaterialTheme {
                Row(Modifier.testTag("row").width(ACROSS.dp).background(Color.White).padding(EDGE.dp)) {
                    FloatingButtons(Modifier.testTag("left")) { Box(Modifier.size(PLATE.dp)) }
                    Spacer(Modifier.weight(1f))
                    FloatingButtons(Modifier.testTag("right")) { Box(Modifier.size(PLATE.dp)) }
                }
            }
        }
        compose.waitForIdle()
        return compose.onNodeWithTag("row").captureToImage().asAndroidBitmap()
    }

    private fun plate(tag: String): Rect = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** How much darker than the white row the spot is. */
    private fun shadowAt(picture: Bitmap, x: Float, y: Float): Int =
        WHITE - android.graphics.Color.green(picture.getPixel(x.roundToInt(), y.roundToInt()))

    @Test
    fun aPlateThrowsAsMuchShadowToItsLeftAsToItsRightAtEitherEndOfTheScreen() {
        val picture = show()

        listOf("left", "right").forEach { end ->
            val at = plate(end)
            val toTheLeft = shadowAt(picture, at.left - OUT, at.center.y)
            val toTheRight = shadowAt(picture, at.right + OUT - 1, at.center.y)
            assertTrue("the plate at the $end throws a shadow: $toTheLeft", toTheLeft > 0)
            assertEquals("the plate at the $end, to its left and to its right", toTheLeft, toTheRight)
        }
    }

    @Test
    fun theShadowIsALittleDeeperBelowThanAbove() {
        val picture = show()
        val at = plate("left")

        val above = shadowAt(picture, at.center.x, at.top - OUT)
        val below = shadowAt(picture, at.center.x, at.bottom + OUT - 1)

        assertTrue("above $above, below $below", below > above)
    }

    private companion object {
        const val ACROSS = 800
        const val EDGE = 12
        const val PLATE = 40
        const val OUT = 2
        const val WHITE = 255
    }
}
