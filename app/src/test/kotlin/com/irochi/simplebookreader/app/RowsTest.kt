package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.ChoiceGround
import com.irochi.simplebookreader.app.common.ChoiceRow
import com.irochi.simplebookreader.app.common.DeedRow
import com.irochi.simplebookreader.app.common.GroupHeading
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.app.common.RowNote
import com.irochi.simplebookreader.app.common.RowsDivider
import com.irochi.simplebookreader.app.common.SwitchRow
import com.irochi.simplebookreader.app.common.Switched
import com.irochi.simplebookreader.app.common.listRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The rows every screen of the app is made of. Whatever kind a row is, it lies on the same
 * ground, which is where a touch on it is marked; and the line between two groups of rows keeps
 * the same way from the row above it and the row below it.
 */
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class RowsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var chosen by mutableStateOf(0)
    private var on by mutableStateOf(false)
    private var done = 0
    private var picked = 0

    /** One row of each kind in a panel 300 across, a line between the second and the third. */
    private fun show(switched: (Boolean) -> Switched = { Switched(it) }) {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.width(PANEL.dp)) {
                    GroupHeading("Group")
                    ChoiceGround(chosen == 0, Modifier.testTag("choice"), onClick = { chosen = 0 }) { Text("First") }
                    ChoiceRow("Second", chosen == 1, comes = chosen != 1) { chosen = 1 }
                    RowsDivider()
                    SwitchRow("Switch", switched(on), Modifier.testTag("switch")) { on = it }
                    DeedRow("Deed", Modifier.testTag("deed")) { done++ }
                    Row(Modifier.testTag("listed").listRow { picked++ }) { Text("Listed") }
                    MenuChoice(R.string.tool_pen, checked = true) {}
                    RowNote("What these do.")
                }
            }
        }
        compose.waitForIdle()
    }

    private fun ground(tag: String): Rect = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test
    fun everyKindOfRowLiesOnTheSameGroundWhichIsWhereATouchIsMarked() {
        show()
        val first = ground("choice")

        assertEquals("eight in from either side of the panel", 8f to PANEL - 8f, first.left to first.right)
        assertEquals("and as tall as any row", 48f, first.height)
        listOf("switch", "deed", "listed").forEach { kind ->
            assertEquals("$kind, from side to side", first.left to first.right, ground(kind).left to ground(kind).right)
        }
        assertEquals(48f, ground("switch").height)
        assertEquals(48f, ground("deed").height)
    }

    @Test
    fun theSwitchAtTheEndOfARowIsSmallBesideItsWordsAndStandsInTheMiddleOfTheRow() {
        show()
        val knob = compose.onNodeWithTag(BookTags.ROW_SWITCH, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val row = ground("switch")

        assertEquals(40f to 24f, knob.width to knob.height)
        assertEquals("as far from the top of its row as from the bottom", knob.top - row.top, row.bottom - knob.bottom)
        assertEquals("and written from the same edge as everything else", row.right - 8f, knob.right)
    }

    @Test
    fun theLineBetweenGroupsKeepsTheSameWayFromTheRowAboveItAndTheRowBelowIt() {
        show()
        val above = compose.onNodeWithText("Second").fetchSemanticsNode().boundsInRoot
        val below = ground("switch")

        // Four, the line itself, and four again.
        assertEquals(9f, below.top - above.bottom)
    }

    @Test
    fun aRowIsChosenSwitchedDoneOrGoneToByATouchAnywhereOnIt() {
        show()

        compose.onNodeWithText("Second").performClick()
        compose.onNodeWithTag("switch").performClick()
        compose.onNodeWithTag("deed").performClick()
        compose.onNodeWithTag("listed").performClick()
        compose.waitForIdle()

        assertEquals(1, chosen)
        compose.onNodeWithText("Second").assertIsSelected()
        compose.onNodeWithTag("switch").assertIsOn()
        assertEquals(1 to 1, done to picked)
        compose.onNodeWithText(context.getString(R.string.tool_pen)).assertIsSelected()
    }

    @Test
    fun theRowThingsComeWithSaysSoOnlyWhileAnotherIsChosen() {
        show()
        val says = context.getString(R.string.row_default)
        compose.onNodeWithText(says, substring = true).assertExists()

        compose.onNodeWithText("Second").performClick()
        compose.waitForIdle()

        compose.onNodeWithText(says, substring = true).assertDoesNotExist()
    }

    @Test
    fun aSwitchSaysHowItComesWhileItIsOtherwiseAndOneThatCannotBeChangedIsNotTouched() {
        assertNull("as it comes, nothing is said", Switched(on = true, comes = true).comesSaid)
        assertNull("nor where nothing is known of how it comes", Switched(on = true).comesSaid)
        assertEquals(R.string.row_default_on, Switched(on = false, comes = true).comesSaid)
        assertEquals(R.string.row_default_off, Switched(on = true, comes = false).comesSaid)
        val fixed = Switched(on = true, comes = false, enabled = false)
        assertNull("one that cannot be changed says nothing", fixed.comesSaid)
        assertNull(Switched(on = true, comes = false).telling(false).comesSaid)
        assertEquals(R.string.row_default_off, Switched(on = true, comes = false).telling(true).comesSaid)

        show { Switched(it, comes = true, enabled = false) }
        compose.onNodeWithTag("switch").assertIsNotEnabled().assertIsOff()
        compose.onNodeWithTag("switch").performClick()
        compose.waitForIdle()
        assertEquals(false, on)
    }

    private companion object {
        const val PANEL = 300
    }
}
