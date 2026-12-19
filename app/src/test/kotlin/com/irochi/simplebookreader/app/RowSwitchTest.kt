package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.SwitchRow
import com.irochi.simplebookreader.app.common.Switched
import com.irochi.simplebookreader.app.common.colorsFor
import com.irochi.simplebookreader.domain.reading.Paper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The switch at the end of a row is the app's own: a track in the theme's accent while on, with
 * the knob at its end, and a quiet track while off, with the knob at its beginning.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class RowSwitchTest {
    @get:Rule
    val compose = createComposeRule()

    private var on by mutableStateOf(false)
    private var paper by mutableStateOf(Paper.LIGHT)
    private var enabled by mutableStateOf(true)

    private fun show() {
        compose.setContent {
            MaterialTheme(colorScheme = colorsFor(paper)) {
                Column(Modifier.width(300.dp).background(Color.White)) {
                    SwitchRow("Switch", Switched(on, enabled = enabled), Modifier.testTag("row")) { on = it }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun switch(): Bitmap {
        compose.waitForIdle()
        return compose.onNodeWithTag(BookTags.ROW_SWITCH, useUnmergedTree = true).captureToImage().asAndroidBitmap()
    }

    /** The colour in the knob's middle when it stands at the track's beginning, and when at its end. */
    private fun Bitmap.atBeginning(): Int = getPixel(height / 2, height / 2)

    private fun Bitmap.atEnd(): Int = getPixel(width - height / 2, height / 2)

    @Test
    fun whileOnTheTrackIsTheThemesAccentAndTheKnobStandsAtItsEnd() {
        on = true
        show()
        val picture = switch()
        val colours = colorsFor(Paper.LIGHT)

        assertEquals("the track, seen where the knob is not", colours.primary.toArgb(), picture.atBeginning())
        assertEquals("the knob", colours.onPrimary.toArgb(), picture.atEnd())
    }

    @Test
    fun whileOffTheKnobStandsAtTheBeginningOfAQuietTrack() {
        show()
        val picture = switch()
        val colours = colorsFor(Paper.LIGHT)

        assertEquals("the knob", colours.surfaceContainerLowest.toArgb(), picture.atBeginning())
        assertNotEquals("the track is not in the accent", colours.primary.toArgb(), picture.atEnd())
        assertTrue("but it is there", picture.atEnd() != Color.White.toArgb())
    }

    @Test
    fun touchingTheRowSlidesTheKnobAcross() {
        show()

        compose.onNodeWithTag("row").performClick()

        // The mark of the touch still lies faintly over the row, so the colours are not exactly the theme's.
        val picture = switch()
        val knob = Color(picture.atEnd()).luminance()
        val track = Color(picture.atBeginning()).luminance()
        assertTrue("a light knob at the end of a track in the accent: $knob, $track", knob > track + CLEARLY)
    }

    @Test
    fun onDarkPaperTheKnobIsLightWhileOffAndNeverADarkHoleInTheTrack() {
        paper = Paper.DARK
        show()

        assertEquals(colorsFor(Paper.DARK).onSurface.toArgb(), switch().atBeginning())
    }

    @Test
    fun aSwitchThatCannotBeChangedIsFaint() {
        on = true
        enabled = false
        show()

        assertNotEquals(colorsFor(Paper.LIGHT).primary.toArgb(), switch().atBeginning())
    }

    private companion object {
        const val CLEARLY = 0.5f
    }
}
