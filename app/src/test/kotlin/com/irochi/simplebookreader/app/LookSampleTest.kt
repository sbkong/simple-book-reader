package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.sample.LocalSampleOffered
import com.irochi.simplebookreader.app.sample.SampleButton
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The sample of the app's look: offered only where the app is still being shaped, and showing
 * the same parts as they are or as they are proposed to be.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "ko-w1280dp-h800dp-land-mdpi")
@RunWith(RobolectricTestRunner::class)
class LookSampleTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun show(offered: Boolean) {
        compose.setContent {
            MaterialTheme { CompositionLocalProvider(LocalSampleOffered provides offered) { SampleButton() } }
        }
        compose.waitForIdle()
    }

    private fun switches(): Int {
        val switch = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        return compose.onAllNodes(switch).fetchSemanticsNodes().size
    }

    @Test
    fun theSampleIsNotOfferedToAReaderOfBooks() {
        show(offered = false)

        compose.onNodeWithTag(BookTags.LOOK_SAMPLE).assertDoesNotExist()
    }

    @Test
    fun theSampleShowsThePartsAsProposedAndAsTheyAreAtTheReadersChoice() {
        show(offered = true)
        compose.onNodeWithTag(BookTags.LOOK_SAMPLE).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(BookTags.LOOK_TO_BE).assertIsSelected()
        assertEquals("what is on or off has a switch: two in the rows, one in the window", 3, switches())
        // Two pages at a time are chosen, which is not how books come: the row they come with says so.
        compose.onNodeWithText(context.getString(R.string.row_default)).assertExists()
        compose.onNodeWithText(context.getString(R.string.view_single)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.row_default)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.view_crop_margins)).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(context.getString(R.string.row_default_off)).assertExists()

        compose.onNodeWithTag(BookTags.LOOK_AS_IS).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(BookTags.LOOK_AS_IS).assertIsSelected()
        assertEquals("as it is only the window has one, its own", 1, switches())
        compose.onNodeWithText(context.getString(R.string.row_default_off)).assertDoesNotExist()
    }
}
