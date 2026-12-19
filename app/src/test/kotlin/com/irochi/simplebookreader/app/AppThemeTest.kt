package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.domain.reading.BarStrengths
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.material3.Text
import com.irochi.simplebookreader.app.common.FloatingButtons
import com.irochi.simplebookreader.app.common.BarsChoice
import com.irochi.simplebookreader.domain.reading.BarStrength
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.InkActions
import com.irochi.simplebookreader.app.annotate.InkLayer
import com.irochi.simplebookreader.app.annotate.PageInk
import com.irochi.simplebookreader.app.common.AppTheme
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.FullScreenChoice
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.ThemeChoice
import com.irochi.simplebookreader.app.common.ThemeMenu
import com.irochi.simplebookreader.app.common.TurnChoice
import com.irochi.simplebookreader.app.common.colorsFor
import com.irochi.simplebookreader.app.common.onDarkPaper
import com.irochi.simplebookreader.app.common.paper
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.Drafts
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.reading.ContentBounds
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The look is really applied: pages are drawn and their pixels looked at. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class AppThemeTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()

    /** A white page with a black mark in its middle, shown in [paper]: the colours of the page and of the mark. */
    private fun pageIn(paper: Paper): Pair<Int, Int> {
        compose.setContent {
            Box(Modifier.size(SIDE.dp).paper(paper).background(Color.White).testTag("page")) {
                Box(Modifier.size(MARK.dp).background(Color.Black))
            }
        }
        val picture = compose.onNodeWithTag("page").captureToImage().asAndroidBitmap()
        return picture.getPixel(picture.width - 2, picture.height - 2) to picture.getPixel(2, 2)
    }

    /**
     * A white page with a black mark in its corner and a line of [color] drawn across both, not
     * yet saved: the colours of the page under the line and of the mark under it.
     */
    private fun lineOver(color: InkColor, kind: PenKind = PenKind.HIGHLIGHTER): Pair<Int, Int> {
        val line = PageAnnotation.Ink(
            PageIndex(0),
            Stroke(listOf(PagePoint(0f, 0.1f), PagePoint(1f, 0.1f)), color, 0.2f, kind),
        )
        val untouched = object : InkActions {
            override fun drew(annotation: PageAnnotation) = Unit
            override fun eraseAt(page: PageIndex, at: PagePoint, pageAspect: Float, starts: Boolean) = Unit
            override fun markText(page: PageIndex, from: PagePoint, to: PagePoint) = Unit
            override fun askNote(page: PageIndex, at: PagePoint) = Unit
        }
        val ink = InkLayer(DeskState(drafts = Drafts.waiting(listOf(line))), untouched)
        compose.setContent {
            Box(Modifier.size(SIDE.dp).background(Color.White).testTag("page")) {
                Box(Modifier.size(MARK.dp).background(Color.Black))
                PageInk(PageIndex(0), ContentBounds.WHOLE_PAGE, ink, Modifier.size(SIDE.dp))
            }
        }
        val picture = compose.onNodeWithTag("page").captureToImage().asAndroidBitmap()
        val across = picture.height / 10
        return picture.getPixel(picture.width - 2, across) to picture.getPixel(2, across)
    }

    @Test
    fun aHighlighterLineNotYetSavedTintsThePaperAndLeavesWhatIsPrintedAsDarkAsItWas() {
        val (paper, mark) = lineOver(InkColor(0x59FFEB3B))

        val tinted = android.graphics.Color.blue(paper) < android.graphics.Color.red(paper) - 20
        assertTrue("the paper is tinted yellow: ${Integer.toHexString(paper)}", tinted)
        assertEquals("the letters stay black", android.graphics.Color.BLACK, mark)
    }

    @Test
    fun aPenLineNotYetSavedCoversWhatIsUnderIt() {
        val (paper, mark) = lineOver(InkColor(0xFFD32F2F.toInt()), PenKind.PEN)

        assertEquals(0xFFD32F2F.toInt(), paper)
        assertEquals("ink covers ink", 0xFFD32F2F.toInt(), mark)
    }

    private fun brightness(color: Int) =
        android.graphics.Color.red(color) + android.graphics.Color.green(color) + android.graphics.Color.blue(color)

    @Test
    fun aLightPageIsShownAsItIs() {
        val (page, mark) = pageIn(Paper.LIGHT)

        assertEquals(android.graphics.Color.WHITE, page)
        assertEquals(android.graphics.Color.BLACK, mark)
    }

    @Test
    fun aDarkPageIsLightInkOnDarkPaper() {
        val (page, mark) = pageIn(Paper.DARK)

        assertTrue("the paper is dark: ${Integer.toHexString(page)}", brightness(page) < DIM)
        assertTrue("the ink is light: ${Integer.toHexString(mark)}", brightness(mark) > BRIGHT)
    }

    private fun parts(color: Int) = Triple(
        android.graphics.Color.red(color),
        android.graphics.Color.green(color),
        android.graphics.Color.blue(color),
    )

    @Test
    fun onDarkPaperLightAndDarkChangePlacesAndTransparencyIsKept() {
        assertEquals(android.graphics.Color.BLACK, onDarkPaper(android.graphics.Color.WHITE))
        assertEquals(android.graphics.Color.WHITE, onDarkPaper(android.graphics.Color.BLACK))
        assertEquals(0xFFE5E5E5.toInt(), onDarkPaper(0xFF1A1A1A.toInt()))
        assertEquals("a see-through colour stays as see-through", 0x59, onDarkPaper(0x59FFEB3B) ushr 24)
    }

    @Test
    fun onDarkPaperAColourKeepsItsHueInsteadOfTurningIntoItsOpposite() {
        val (redR, redG, redB) = parts(onDarkPaper(0xFFD32F2F.toInt()))
        assertTrue("red ink is still red, and lighter", redR > redG + 60 && redR > redB + 60 && redR > 211)

        val (blueR, blueG, blueB) = parts(onDarkPaper(0xFF1976D2.toInt()))
        assertTrue("blue ink is still blue", blueB > blueR + 60 && blueB > blueG + 60)

        val (greenR, greenG, greenB) = parts(onDarkPaper(0xFF388E3C.toInt()))
        assertTrue("green ink is still green", greenG > greenR + 60 && greenG > greenB + 60)

        val (yellowR, yellowG, yellowB) = parts(onDarkPaper(0xFFFFEB3B.toInt()))
        assertTrue("a yellow marker is still yellow, not blue", yellowR > yellowB && yellowG > yellowB)
    }

    @Test
    fun aSepiaPageIsWarmPaperWithDarkInk() {
        val (page, mark) = pageIn(Paper.SEPIA)

        val red = android.graphics.Color.red(page)
        val blue = android.graphics.Color.blue(page)
        assertTrue("the paper is warm, not white: ${Integer.toHexString(page)}", red > blue + WARMTH && red > 200)
        assertTrue("the ink stays dark: ${Integer.toHexString(mark)}", brightness(mark) < DIM)
    }

    @Test
    fun eachLookHasItsOwnScreenColours() {
        assertTrue(colorsFor(Paper.LIGHT).background.luminance() > 0.9f)
        assertTrue(colorsFor(Paper.DARK).background.luminance() < 0.1f)
        assertEquals("the dark look is black all through", Color.Black, colorsFor(Paper.DARK).background)
        assertEquals(Color.Black, colorsFor(Paper.DARK).surface)
        val floating = colorsFor(Paper.DARK).surfaceContainer
        assertTrue("what floats over it can still be told from it", floating != Color.Black)
        val sepia = colorsFor(Paper.SEPIA)
        assertTrue(sepia.background.red > sepia.background.blue)
        assertTrue("text on sepia is dark", sepia.onBackground.luminance() < 0.2f)
    }

    @Test
    fun onOldPaperWhatIsChosenSwitchedOnOrTouchedIsWarmLikeThePaperAndNotTheThemesViolet() {
        val sepia = colorsFor(Paper.SEPIA)
        val warm = mapOf(
            "what is switched on" to sepia.primary,
            "its ground" to sepia.primaryContainer,
            "a chosen row" to sepia.secondaryContainer,
            "a track" to sepia.surfaceVariant,
            "a line" to sepia.outline,
            "a faint line" to sepia.outlineVariant,
            "the deepest shade" to sepia.surfaceContainerHighest,
            "the second colour" to sepia.secondary,
            "the tint of what is lifted" to sepia.surfaceTint,
        )
        warm.forEach { (what, colour) -> assertTrue("$what is warm", colour.red > colour.blue + WARMER) }
        val panel = sepia.surfaceContainerHigh.luminance()
        val chosen = sepia.secondaryContainer.luminance()
        assertTrue("a chosen row is told from the panel it lies on: $panel, $chosen", panel - chosen > 0.1f)
        val read = (sepia.surface.luminance() + 0.05f) / (sepia.primary.luminance() + 0.05f)
        assertTrue("words in the colour of what can be touched are read on the paper: $read", read >= 4.5f)
        assertTrue(sepia.onSecondaryContainer.luminance() < 0.1f)
    }

    @Test
    fun theChosenLookReachesEverythingInsideAndFollowingTheDeviceMeansLightOnALightDevice() {
        var theme by mutableStateOf(ReaderTheme.SYSTEM)
        var paper: Paper? = null
        var background: Color? = null
        compose.setContent {
            AppTheme(ThemeChoice(theme) {}) {
                paper = LocalPaper.current
                background = MaterialTheme.colorScheme.background
            }
        }
        compose.waitForIdle()
        assertEquals(Paper.LIGHT, paper)

        theme = ReaderTheme.SEPIA
        compose.waitForIdle()
        assertEquals(Paper.SEPIA, paper)
        assertEquals(colorsFor(Paper.SEPIA).background, background)
    }

    @Test
    @Config(qualifiers = "night")
    fun followingTheDeviceMeansDarkOnADarkDevice() {
        var paper: Paper? = null
        compose.setContent { AppTheme(ThemeChoice(ReaderTheme.SYSTEM) {}) { paper = LocalPaper.current } }
        compose.waitForIdle()

        assertEquals(Paper.DARK, paper)
    }

    @Test
    fun theMenuOffersEveryLookAndTellsWhichOneWasChosen() {
        val chosen = mutableListOf<ReaderTheme>()
        compose.setContent { AppTheme(ThemeChoice(ReaderTheme.LIGHT) { chosen += it }) { ThemeMenu() } }

        listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark, R.string.theme_sepia).forEach {
            compose.openSettings()
            // The choices scroll under the sample book where the screen is small.
            compose.onNodeWithText(context.getString(it)).performScrollTo().performClick()
            compose.waitForIdle()
        }

        assertEquals(listOf(ReaderTheme.SYSTEM, ReaderTheme.LIGHT, ReaderTheme.DARK, ReaderTheme.SEPIA), chosen)
    }

    @Test
    fun theMenuOffersEveryPageTurnEffectAndTellsWhichOneWasChosen() {
        val chosen = mutableListOf<TurnEffect>()
        val turn = TurnChoice(TurnEffect.SLIDE) { chosen += it }
        compose.setContent { AppTheme(ThemeChoice(ReaderTheme.LIGHT) {}, turn) { ThemeMenu() } }

        listOf(R.string.turn_none, R.string.turn_fade, R.string.turn_slide).forEach {
            compose.openSettings()
            // The settings are a screen with a tab for each kind of setting.
            compose.onNodeWithTag(BookTags.settingsTab("turn")).performClick()
            // The choices scroll under the sample book where the screen is small.
            compose.onNodeWithText(context.getString(it)).performScrollTo().performClick()
            compose.waitForIdle()
        }

        assertEquals(listOf(TurnEffect.NONE, TurnEffect.FADE, TurnEffect.SLIDE), chosen)
    }

    @Test
    fun theMenuSwitchesFullScreenOnAndOffAndShowsWhichItIs() {
        val chosen = mutableListOf<Boolean>()
        var on by mutableStateOf(false)
        compose.setContent {
            val fullScreen = FullScreenChoice(on) {
                chosen += it
                on = it
            }
            AppTheme(ThemeChoice(ReaderTheme.LIGHT) {}, fullScreen = fullScreen) { ThemeMenu() }
        }

        repeat(2) {
            compose.openSettings()
            compose.onNodeWithText(context.getString(R.string.full_screen)).performScrollTo().performClick()
            compose.waitForIdle()
        }

        assertEquals(listOf(true, false), chosen)
    }

    @Test
    fun theMenuSetsHowStronglyWhatFloatsAboveAndBelowShowsEachOnItsOwnSlider() {
        val chosen = mutableListOf<BarStrengths>()
        var strengths by mutableStateOf(BarStrengths())
        compose.setContent {
            val bars = BarsChoice(shown = true, strengths = strengths, onStrengths = {
                chosen += it
                strengths = it
            }) {}
            AppTheme(ThemeChoice(ReaderTheme.LIGHT) {}, bars = bars) {
                ThemeMenu()
                FloatingButtons(Modifier.testTag("plate")) { Text("x") }
            }
        }

        compose.openSettings()
        // The name says what is set; how strongly, the number on the slider's thumb says.
        shown(context.getString(R.string.bar_strength_above))
        val above = compose.onNodeWithTag(BookTags.BAR_STRENGTH)
        // The slider is told the percent itself, as the number on its thumb says it.
        above.performSemanticsAction(SemanticsActions.SetProgress) { check(it(50f)) }
        compose.waitForIdle()
        val below = compose.onNodeWithTag(BookTags.BAR_STRENGTH_BELOW)
        below.performSemanticsAction(SemanticsActions.SetProgress) { check(it(80f)) }
        compose.waitForIdle()

        val half = BarStrengths(above = BarStrength(50))
        assertEquals(listOf(half, half.copy(below = BarStrength(80))), chosen)
        shown(context.getString(R.string.bar_strength_below))
        compose.onNodeWithTag("plate").assertIsDisplayed()
    }

    /** The settings scroll where the screen is small: a line is brought into sight and must then be there. */
    private fun shown(text: String) = compose.onNodeWithText(text).performScrollTo().assertIsDisplayed()

    @Test
    fun theMenuSaysNothingAboutTurningPagesWhereThatCannotBeChosen() {
        compose.setContent { AppTheme(ThemeChoice(ReaderTheme.LIGHT) {}) { ThemeMenu() } }

        compose.openSettings()

        shown(context.getString(R.string.theme_sepia))
        compose.onNodeWithText(context.getString(R.string.turn_slide)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.full_screen)).assertDoesNotExist()
    }

    @Test
    fun thereIsNoMenuWhereTheLookCannotBeChosen() {
        compose.setContent { CompositionLocalProvider { ThemeMenu() } }

        compose.onNodeWithTag(BookTags.THEME).assertDoesNotExist()
    }

    private companion object {
        const val SIDE = 100
        const val MARK = 20
        const val DIM = 150
        const val BRIGHT = 600
        const val WARMTH = 15
        const val WARMER = 0.05f
    }
}
