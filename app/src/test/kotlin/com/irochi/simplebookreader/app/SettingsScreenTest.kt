package com.irochi.simplebookreader.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.AppTheme
import com.irochi.simplebookreader.app.common.BarsChoice
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.FullScreenChoice
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.PenChoice
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.common.SettingsScreen
import com.irochi.simplebookreader.app.common.ThemeChoice
import com.irochi.simplebookreader.app.common.TurnChoice
import com.irochi.simplebookreader.app.common.drawsHere
import com.irochi.simplebookreader.app.common.sampleTextOf
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The settings on a screen of their own: a tab for each kind of setting, and a sample that shows
 * at once what is chosen. The samples are really drawn and their pixels looked at.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var theme by mutableStateOf(ReaderTheme.LIGHT)
    private var effect by mutableStateOf(TurnEffect.SLIDE)
    private var habits by mutableStateOf(emptySet<PenHabit>())
    private var closed = 0

    /** Everything that can be chosen is offered, as in the app. */
    private fun showAll() {
        compose.setContent {
            val turn = TurnChoice(effect) { effect = it }
            val bars = BarsChoice(shown = true) {}
            AppTheme(ThemeChoice(theme) { theme = it }, turn, bars, FullScreenChoice(false) {}) {
                val pen = PenChoice(habits) { habit, taken -> habits = if (taken) habits + habit else habits - habit }
                CompositionLocalProvider(LocalPenChoice provides pen) { SettingsScreen { closed++ } }
            }
        }
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    private fun tab(name: String) {
        compose.onNodeWithTag(BookTags.settingsTab(name)).performClick()
        compose.waitForIdle()
    }

    private fun choose(label: Int) {
        compose.onNodeWithText(text(label)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun sample(): Bitmap {
        compose.waitForIdle()
        return compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).captureToImage().asAndroidBitmap()
    }

    /** How many of the picture's pixels are nearly black. */
    private fun dark(picture: Bitmap): Int = (0 until picture.width step 3).sumOf { x ->
        (0 until picture.height step 3).count { y ->
            val color = picture.getPixel(x, y)
            android.graphics.Color.red(color) < DIM && android.graphics.Color.green(color) < DIM
        }
    }

    /** How many of the picture's pixels are the blue the sample pen draws with. */
    private fun blue(picture: Bitmap): Int = (0 until picture.width).sumOf { x ->
        (0 until picture.height).count { y ->
            val color = picture.getPixel(x, y)
            // A thin slanting line is partly its own blue and partly the paper under it.
            android.graphics.Color.blue(color) > BRIGHT && android.graphics.Color.red(color) < BRIGHT
        }
    }

    @Test
    fun thereIsATabForTheLookForTurningForThePenAndAboutTheApp() {
        showAll()

        val tabs = listOf("look", "turn", "pen", "about")
        tabs.forEach { compose.onNodeWithTag(BookTags.settingsTab(it)).assertExists() }
        compose.onNodeWithText(text(R.string.settings_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.theme_sepia)).assertExists()
        compose.onNodeWithText(text(R.string.turn_slide)).assertDoesNotExist()
    }

    @Test
    fun aTabIsLeftOutWhereItsChoiceIsNotOffered() {
        compose.setContent { AppTheme(ThemeChoice(ReaderTheme.LIGHT) {}) { SettingsScreen {} } }

        compose.onNodeWithTag(BookTags.settingsTab("look")).assertExists()
        compose.onNodeWithTag(BookTags.settingsTab("about")).assertExists()
        compose.onNodeWithTag(BookTags.settingsTab("turn")).assertDoesNotExist()
        compose.onNodeWithTag(BookTags.settingsTab("pen")).assertDoesNotExist()
    }

    @Test
    fun theSampleOfTheLookIsShownOnThePaperChosenAtOnce() {
        showAll()
        val light = dark(sample())

        choose(R.string.theme_dark)

        assertEquals(ReaderTheme.DARK, theme)
        assertTrue("the sample page is dark now: $light, ${dark(sample())}", dark(sample()) > light * 3)
        compose.onNodeWithTag(BookTags.SETTINGS_SCREEN).assertExists()
    }

    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    @Test
    fun onAWideScreenTheSampleStandsBesideTheChoices() {
        showAll()

        val choices = compose.onNodeWithTag(BookTags.SETTINGS_CLOSE).fetchSemanticsNode().boundsInRoot
        val shown = compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).fetchSemanticsNode().boundsInRoot
        assertTrue("the sample begins to the right of the choices: $choices, $shown", shown.left > choices.right)
        assertTrue("and is as tall as the screen", shown.height > TALL)
    }

    @Test
    fun theSampleOfTurningTurnsToTheNextPageByTheEffectChosenAndAgainWhenTouched() {
        showAll()
        tab("turn")

        choose(R.string.turn_flip)
        assertEquals(TurnEffect.FLIP, effect)
        compose.onNodeWithText(context.getString(R.string.sample_heading, 2)).assertExists()

        val turnedOnce = sample()
        compose.onNodeWithTag(BookTags.SAMPLE_TURN).performClick()
        choose(R.string.turn_none)
        choose(R.string.turn_fade)

        assertEquals(TurnEffect.FADE, effect)
        assertTrue("the page arrived at is shown once the turn is over", turnedOnce.sameAs(sample()))
    }

    @Test
    fun choosingTheEffectAlreadyInEffectTurnsTheSampleAgain() {
        showAll()
        tab("turn")
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(SETTLED)
        val atRest = compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).captureToImage().asAndroidBitmap()

        compose.onNodeWithText(text(R.string.turn_slide)).performClick()
        compose.mainClock.advanceTimeBy(MIDWAY)

        val turning = compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).captureToImage().asAndroidBitmap()
        assertEquals("the effect is the one it was", TurnEffect.SLIDE, effect)
        assertFalse("and the sample is on its way to the next page again", atRest.sameAs(turning))
    }

    @Test
    fun theSamplesPageBeginsBelowTheButtonsThatFloatOverIt() {
        showAll()

        val heading = compose.onNodeWithText(context.getString(R.string.sample_heading, 1)).fetchSemanticsNode()
        val sample = compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).fetchSemanticsNode().boundsInRoot
        // The room round the sample is 16 and the buttons' plate ends 54 down the page.
        assertTrue("clear of the buttons: ${heading.boundsInRoot}", heading.boundsInRoot.top - sample.top > CLEAR)
    }

    @Test
    fun theSamplePagesAreTheOpeningOfTheAppsOwnSampleBook() {
        showAll()
        compose.onNodeWithText(text(R.string.sample_text_1)).assertExists()

        tab("turn")
        choose(R.string.turn_none)
        compose.onNodeWithText(text(R.string.sample_text_2)).assertExists()
        assertEquals(R.string.sample_text_1, sampleTextOf(1))
        assertEquals(R.string.sample_text_2, sampleTextOf(2))
    }

    @Test
    fun everyWayOfThePenHasALineThatSaysWhatItDoes() {
        showAll()
        tab("pen")

        listOf(
            R.string.habit_pen_only, R.string.habit_touch_begins,
            R.string.habit_kept_for_writing, R.string.habit_kept_from_back,
        ).forEach { compose.onNodeWithText(text(it)).assertExists() }
        choose(PenHabit.KEPT_FOR_WRITING.label)
        assertEquals(setOf(PenHabit.KEPT_FOR_WRITING), habits)
    }

    @Test
    fun onThePensSampleAFingerDrawsUnlessOnlyThePenMay() {
        showAll()
        tab("pen")
        val clean = blue(sample())
        compose.onNodeWithText(text(R.string.sample_pen_and_finger)).assertExists()

        scribble()
        val drawn = blue(sample())
        assertTrue("a finger drew: $clean, $drawn", drawn > clean + LINE)

        choose(PenHabit.ONLY_THE_PEN_DRAWS.label)
        // The words over the page have changed, so the page is measured anew.
        val cleanAgain = blue(sample())
        assertTrue("what was drawn went with the change: $drawn, $cleanAgain", cleanAgain < drawn - LINE)
        compose.onNodeWithText(text(R.string.sample_pen_only)).assertExists()

        scribble()
        assertEquals("a finger draws nothing now", cleanAgain, blue(sample()))
    }

    private fun scribble() {
        compose.onNodeWithTag(BookTags.SAMPLE_PEN).performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.4f), Offset(width * 0.8f, height * 0.6f))
        }
        compose.waitForIdle()
    }

    @Test
    fun aPenAlwaysDrawsOnTheSampleAndAFingerOnlyWhileItMay() {
        assertTrue(drawsHere(PointerType.Stylus, penOnly = true))
        assertTrue(drawsHere(PointerType.Eraser, penOnly = true))
        assertFalse(drawsHere(PointerType.Touch, penOnly = true))
        assertTrue(drawsHere(PointerType.Touch, penOnly = false))
    }

    @Test
    fun theLastTabTellsTheVersionAndOpensTheLicences() {
        showAll()
        tab("about")

        compose.onNodeWithText(context.getString(R.string.settings_version, VERSION), substring = true).assertExists()
        choose(R.string.licenses_title)

        compose.onNodeWithTag(BookTags.LICENSES_LIST).assertExists()
    }

    @Test
    fun theArrowGoesBackAndTheChoiceMadeIsKept() {
        showAll()
        choose(R.string.theme_sepia)

        compose.onNodeWithTag(BookTags.SETTINGS_CLOSE).performClick()

        assertEquals(1, closed)
        assertEquals(ReaderTheme.SEPIA, theme)
        assertNotEquals(ReaderTheme.LIGHT, theme)
    }

    private companion object {
        const val DIM = 70
        const val BRIGHT = 200
        const val TALL = 600f
        const val SETTLED = 2_000L
        const val MIDWAY = 300L
        const val CLEAR = 60f

        /** A line drawn across the sample page is at least so many pixels of blue. */
        const val LINE = 40
        const val VERSION = ""
    }
}
