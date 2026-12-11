package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import org.junit.Assert.assertEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.TurnChoice
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.TurnEffect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Putting the bars away with a tap, and the effect pages are turned with. */
@RunWith(RobolectricTestRunner::class)
class ReaderBarsAndTurnsTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val storage =
        ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
    private val tools = ReaderTools(
        openPages = { FakePages() },
        onExport = { },
        deskFor = { book, file ->
            AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), InMemoryPens())
        },
    )

    private lateinit var viewModel: ReaderViewModel

    /** Shows the book; with [turn] the screen is told which effect the reader chose, as the app tells it. */
    private fun show(turn: TurnChoice? = null) {
        runBlocking { library.add(book) }
        viewModel = ReaderViewModel(book.id, storage)
        compose.setContent {
            CompositionLocalProvider(LocalTurnChoice provides turn) { ReaderScreen(viewModel, tools, onClose = {}) }
        }
    }

    private fun indicator() = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR)

    private fun page() = compose.onNodeWithTag(ReaderTags.PAGE)

    private fun tapMiddle() {
        page().performTouchInput { click(center) }
        compose.waitForIdle()
    }

    @Test
    fun aTapInTheMiddleOfThePagePutsTheBarsAwayAndAnotherBringsThemBack() {
        show()
        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()

        tapMiddle()

        compose.onNodeWithTag(BookTags.CONTENTS).assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.reader_page_slider)).assertDoesNotExist()
        indicator().assertDoesNotExist()

        tapMiddle()

        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.reader_page_slider)).assertIsDisplayed()
        indicator().assertTextEquals("1 / 3")
    }

    @Test
    fun aTapAtTheSideTurnsThePageAndLeavesTheBarsAlone() {
        show()

        page().performTouchInput { click(Offset(width * 0.9f, height / 2f)) }
        compose.waitForIdle()

        indicator().assertTextEquals("2 / 3")
        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()
    }

    @Test
    fun theBarsComeBackWhileAnnotatingEvenIfTheyWerePutAway() {
        show()
        tapMiddle()
        compose.onNodeWithTag(BookTags.CONTENTS).assertDoesNotExist()
        tapMiddle()

        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag(BookTags.CONTENTS).assertIsDisplayed()
    }

    private fun showTurningWith(effect: TurnEffect) = show(TurnChoice(effect) {})

    @Test
    fun withASlidingTurnThePageStillEndsUpOnTheNextOneAndBackAgain() {
        showTurningWith(TurnEffect.SLIDE)

        page().performTouchInput { click(Offset(width * 0.9f, height / 2f)) }
        compose.waitForIdle()
        indicator().assertTextEquals("2 / 3")
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(1))).assertIsDisplayed()
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).assertDoesNotExist()

        page().performTouchInput { click(Offset(width * 0.1f, height / 2f)) }
        compose.waitForIdle()
        indicator().assertTextEquals("1 / 3")
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).assertIsDisplayed()
    }

    @Test
    fun withAFadingTurnThePageStillEndsUpOnTheNextOne() {
        showTurningWith(TurnEffect.FADE)

        page().performTouchInput { click(Offset(width * 0.9f, height / 2f)) }
        compose.waitForIdle()

        indicator().assertTextEquals("2 / 3")
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(1))).assertIsDisplayed()
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).assertDoesNotExist()
    }

    private fun read(page: Int) = compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(page)))

    private fun beside(page: Int) = compose.onNodeWithTag(ReaderTags.pageBeside(PageIndex(page)))

    @Test
    fun turningLikeABookTheNextPageIsKeptReadyAndComesUpUnderTheOneThatLifts() {
        showTurningWith(TurnEffect.FLIP)
        read(0).assertIsDisplayed()
        beside(1).assertIsNotDisplayed()

        compose.mainClock.autoAdvance = false
        page().performTouchInput { click(Offset(width * 0.9f, height / 2f)) }
        compose.mainClock.advanceTimeBy(150)

        read(0).assertIsDisplayed()
        beside(1).assertIsDisplayed()

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        indicator().assertTextEquals("2 / 3")
        read(1).assertIsDisplayed()
        beside(0).assertIsNotDisplayed()
        beside(2).assertIsNotDisplayed()
    }

    @Test
    fun aFingerPullsThePageOverPartOfTheWayAndLettingGoEarlyLetsItFallBack() {
        showTurningWith(TurnEffect.FLIP)

        page().performTouchInput {
            down(center)
            moveBy(Offset(-30f, 0f))
            moveBy(Offset(-30f, 0f))
        }
        compose.waitForIdle()
        beside(1).assertIsDisplayed()
        indicator().assertTextEquals("1 / 3")

        page().performTouchInput { up() }
        compose.waitForIdle()

        indicator().assertTextEquals("1 / 3")
        read(0).assertIsDisplayed()
        beside(1).assertIsNotDisplayed()
    }

    @Test
    fun aFingerThatPullsThePageFarEnoughTurnsIt() {
        showTurningWith(TurnEffect.FLIP)

        page().performTouchInput {
            down(center)
            moveBy(Offset(-60f, 0f))
            moveBy(Offset(-60f, 0f))
            up()
        }
        compose.waitForIdle()

        indicator().assertTextEquals("2 / 3")
        read(1).assertIsDisplayed()
    }

    @Test
    fun nothingFollowsAFingerPullingPastTheFrontOfTheBookOrUpAndDown() {
        showTurningWith(TurnEffect.SLIDE)

        page().performTouchInput {
            down(center)
            moveBy(Offset(60f, 0f))
        }
        compose.waitForIdle()
        beside(1).assertIsNotDisplayed()

        page().performTouchInput {
            moveBy(Offset(-70f, 90f))
        }
        compose.waitForIdle()
        beside(1).assertIsNotDisplayed()
        page().performTouchInput { up() }
    }

    @Test
    fun withoutAnEffectNoPageIsKeptBesideTheOneBeingReadAndNoneFollowsTheFinger() {
        showTurningWith(TurnEffect.NONE)
        beside(1).assertDoesNotExist()

        page().performTouchInput {
            down(center)
            moveBy(Offset(-60f, 0f))
        }
        compose.waitForIdle()
        beside(1).assertDoesNotExist()
        page().performTouchInput { up() }
    }

    @Test
    fun aJumpThroughTheBookIsSimplyThereAndTurningBackRightAfterATurnEndsOnThePageBefore() {
        showTurningWith(TurnEffect.FLIP)

        compose.runOnIdle { viewModel.goTo(PageIndex(2)) }
        compose.waitForIdle()
        read(2).assertIsDisplayed()
        indicator().assertTextEquals("3 / 3")

        compose.mainClock.autoAdvance = false
        compose.runOnUiThread { viewModel.previous() }
        compose.mainClock.advanceTimeBy(100)
        compose.runOnUiThread { viewModel.next() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        indicator().assertTextEquals("3 / 3")
        read(2).assertIsDisplayed()
        beside(1).assertIsNotDisplayed()
    }

    private fun tapRightSide() = page().performTouchInput { click(Offset(width * 0.9f, height / 2f)) }

    @Test
    fun aTurnAskedForWhileOneIsUnderWayIsPlayedAfterItAndNotLeftOut() {
        showTurningWith(TurnEffect.SLIDE)
        compose.mainClock.autoAdvance = false

        tapRightSide()
        compose.mainClock.advanceTimeBy(100)
        tapRightSide()
        compose.mainClock.advanceTimeBy(250)

        // The first turn was hurried to its end; the second is now under way from the page it reached.
        indicator().assertTextEquals("3 / 3")
        read(1).assertIsDisplayed()
        beside(2).assertIsDisplayed()

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        read(2).assertIsDisplayed()
        beside(1).assertIsNotDisplayed()
    }

    @Test
    fun whileATurnIsUnderWayTheViewBeyondItIsMadeReady() {
        showTurningWith(TurnEffect.FLIP)
        beside(2).assertDoesNotExist()
        compose.mainClock.autoAdvance = false

        tapRightSide()
        compose.mainClock.advanceTimeBy(100)

        beside(2).assertExists()
        beside(2).assertIsNotDisplayed()
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun aFingerDraggingPagesThatAreStillTurningFindsThemWhereTheyWereGoing() {
        showTurningWith(TurnEffect.FLIP)
        compose.mainClock.autoAdvance = false

        tapRightSide()
        compose.mainClock.advanceTimeBy(100)
        page().performTouchInput {
            down(center)
            moveBy(Offset(-60f, 0f))
            moveBy(Offset(-60f, 0f))
        }
        compose.mainClock.advanceTimeBy(50)

        read(1).assertIsDisplayed()
        beside(2).assertIsDisplayed()

        page().performTouchInput { up() }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        indicator().assertTextEquals("3 / 3")
        read(2).assertIsDisplayed()
    }

    @Test
    fun theBookFollowsTheBarAtTheBottomWhileItIsDraggedAndTurnsWithNoEffectMeanwhile() {
        showTurningWith(TurnEffect.FLIP)
        val slider = compose.onNodeWithTag(ReaderTags.PAGE_SLIDER)
        beside(1).assertExists()

        slider.performTouchInput {
            down(center)
            moveTo(centerRight)
        }
        compose.waitForIdle()
        indicator().assertTextEquals("3 / 3")
        read(2).assertIsDisplayed()
        beside(1).assertDoesNotExist()

        slider.performTouchInput { moveTo(center) }
        compose.waitForIdle()
        indicator().assertTextEquals("2 / 3")

        slider.performTouchInput { up() }
        compose.waitForIdle()
        indicator().assertTextEquals("2 / 3")
        val shown = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals("let go, the handle stands at the page", 1f, shown.current, 0.01f)
        beside(0).assertExists()
    }
}
