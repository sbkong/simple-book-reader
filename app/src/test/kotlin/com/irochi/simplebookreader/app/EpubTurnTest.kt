package com.irochi.simplebookreader.app

import android.app.Activity
import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.TurnChoice
import com.irochi.simplebookreader.app.common.sheet
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.EpubTurn
import com.irochi.simplebookreader.app.epub.InkHand
import com.irochi.simplebookreader.app.epub.InkOverlay
import com.irochi.simplebookreader.app.epub.InkState
import com.irochi.simplebookreader.app.epub.InkTool
import com.irochi.simplebookreader.app.epub.TurnCurtain
import com.irochi.simplebookreader.app.epub.TurnStage
import com.irochi.simplebookreader.app.epub.pictureOf
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Sheet
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TurnEffect
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** The turn of an EPUB's pages: a picture of the pages being left, held over them and taken away. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EpubTurnTest {
    @get:Rule
    val compose = createComposeRule()

    private val asks = MutableSharedFlow<PageAsk>(extraBufferCapacity = 64)
    private val went = mutableListOf<Side>()
    private var effect = TurnEffect.FLIP
    private var noPagesToward = emptySet<Side>()
    private var shot: ImageBitmap? = ImageBitmap(4, 4)
    private val turn = EpubTurn()

    private fun start() {
        val stage = TurnStage({ effect }, { WIDTH }, { shot }) { side -> side !in noPagesToward && went.add(side) }
        compose.setContent {
            LaunchedEffect(Unit) { turn.follow(asks, stage) }
            Box(Modifier.size(100.dp)) { TurnCurtain(turn, WIDTH) }
        }
        compose.waitForIdle()
    }

    private fun ask(vararg asked: PageAsk) {
        asked.forEach { assertTrue(asks.tryEmit(it)) }
        compose.waitForIdle()
    }

    private fun curtain() = compose.onNodeWithTag(EpubTags.TURNING)

    /** The picture stays a moment longer, until the pages under it are back where they were. */
    private fun putBack() {
        compose.mainClock.advanceTimeBy(300)
        compose.waitForIdle()
    }

    private fun lifted() = turn.look().leaving.single().lifted

    @Test
    fun aTapAtASideTurnsThePagesUnderAPictureOfTheOldOnesWhichThenLiftsAway() {
        start()
        compose.mainClock.autoAdvance = false

        assertTrue(asks.tryEmit(PageAsk.Turn(Side.RIGHT)))
        compose.mainClock.advanceTimeBy(150)

        assertEquals(listOf(Side.RIGHT), went)
        curtain().assertExists()
        assertTrue("what lies over the pages has stepped aside", turn.bare)
        assertTrue("part of the way: ${lifted()}", lifted() > 5f && lifted() < 90f)
        assertEquals("hinged away from the side turned to", 0f, turn.look().leaving.single().hinge)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        curtain().assertDoesNotExist()
        assertFalse(turn.bare)
        assertEquals(Sheet(), turn.look().arriving.single())
    }

    @Test
    fun withoutAnEffectThePagesSimplyTurn() {
        effect = TurnEffect.NONE
        start()

        ask(PageAsk.Turn(Side.LEFT))

        assertEquals(listOf(Side.LEFT), went)
        curtain().assertDoesNotExist()
    }

    @Test
    fun atTheEndOfTheBookNothingIsHeldUpAndWhenNoPictureCanBeTakenThePagesStillTurn() {
        noPagesToward = setOf(Side.RIGHT)
        start()
        ask(PageAsk.Turn(Side.RIGHT))
        assertTrue(went.isEmpty())
        assertNull(turn.picture)

        shot = null
        ask(PageAsk.Turn(Side.LEFT))
        assertEquals(listOf(Side.LEFT), went)
        assertNull(turn.picture)
    }

    @Test
    fun thePictureFollowsAFingerAndFarEnoughTheTurnIsFinished() {
        start()

        ask(PageAsk.Pulled(0f), PageAsk.Pulled(-100f))
        assertEquals("the pages turn under the picture at once", listOf(Side.RIGHT), went)
        curtain().assertExists()
        assertEquals("a quarter of the way across", 41.41f, lifted(), 0.01f)

        ask(PageAsk.Pulled(-200f))
        assertEquals(60f, lifted(), 0.01f)

        ask(PageAsk.Pulled(40f))
        assertEquals("pulled back past where it began, the picture lies flat", 0f, lifted(), 0.01f)

        ask(PageAsk.Pulled(-200f), PageAsk.Released(-200f))
        curtain().assertDoesNotExist()
        assertEquals(listOf(Side.RIGHT), went)
    }

    @Test
    fun lettingGoEarlyOrOnTheOtherSidePutsThePagesBackWhereTheyWere() {
        start()

        ask(PageAsk.Pulled(-100f), PageAsk.Released(-40f))
        assertEquals(listOf(Side.RIGHT, Side.LEFT), went)
        putBack()
        curtain().assertDoesNotExist()

        ask(PageAsk.Pulled(120f), PageAsk.Released(-120f))
        putBack()
        assertEquals(listOf(Side.RIGHT, Side.LEFT, Side.LEFT, Side.RIGHT), went)
        curtain().assertDoesNotExist()
    }

    @Test
    fun withoutAnEffectNothingFollowsTheFingerButALongEnoughDragStillTurns() {
        effect = TurnEffect.NONE
        start()

        ask(PageAsk.Pulled(-100f))
        assertTrue(went.isEmpty())
        curtain().assertDoesNotExist()

        ask(PageAsk.Released(-100f))
        assertEquals(listOf(Side.RIGHT), went)

        ask(PageAsk.Pulled(30f), PageAsk.Released(30f))
        assertEquals("too short to mean a turn", listOf(Side.RIGHT), went)
    }

    @Test
    fun aFingerPullingPastTheEndOfTheBookHoldsNothingUpAndTurnsNothing() {
        noPagesToward = setOf(Side.LEFT)
        start()

        ask(PageAsk.Pulled(100f), PageAsk.Pulled(200f), PageAsk.Released(200f))

        assertTrue(went.isEmpty())
        curtain().assertDoesNotExist()

        ask(PageAsk.Pulled(-200f), PageAsk.Released(-200f))
        assertEquals("the next finger is answered afresh", listOf(Side.RIGHT), went)
    }

    @Test
    fun aLiftedSheetIsDrawnNarrowerInShadeAndThrowsAShadowBesideItsFreeEdge() {
        compose.setContent {
            Box(Modifier.size(100.dp).background(Color.White).testTag("under")) {
                val lifted = Sheet(lifted = 60f, hinge = 0f, shade = 0.5f)
                Box(Modifier.size(100.dp).sheet(0) { lifted }.background(Color.Red))
            }
        }

        val picture = compose.onNodeWithTag("under").captureToImage().asAndroidBitmap()
        val middle = picture.height / 2
        val onSheet = picture.getPixel(picture.width / 5, middle)
        val past = picture.getPixel(picture.width - 2, middle)

        val red = AndroidColor.red(onSheet)
        assertTrue("the sheet is in shade: ${Integer.toHexString(onSheet)}", red in 100..160)
        assertEquals("far past its edge the page under it shows", AndroidColor.WHITE, past)
        val greys = (0 until picture.width).map { picture.getPixel(it, middle) }
            .filter { AndroidColor.green(it) in 150..250 && AndroidColor.red(it) == AndroidColor.green(it) }
        assertTrue("a shadow lies beside the free edge", greys.isNotEmpty())
    }

    /** The area the reader draws on, over white pages, with a thick pen of [color] or the highlighter in hand. */
    private fun drawOnPages(tool: InkTool, color: Int) {
        val thick = Nib(InkColor(color), size = 100)
        val pens = Pens().with(PenKind.PEN, thick).with(PenKind.HIGHLIGHTER, thick)
        val hand = InkHand(onLine = {}, onRub = { _, _, _ -> }, onTurn = {})
        compose.setContent {
            Box(Modifier.size(200.dp).background(Color.White).testTag("pages")) {
                InkOverlay(InkState(on = true, tool = tool, pens = pens), hand)
            }
        }
    }

    private fun pixelOfPages(x: Int, y: Int): Int =
        compose.onNodeWithTag("pages").captureToImage().asAndroidBitmap().getPixel(x, y)

    @Test
    fun theLineUnderThePenIsShownInItsColourWhileItIsDrawnAndASingleTouchLeavesADot() {
        drawOnPages(InkTool.PEN, color = 0xFFFF0000.toInt())

        compose.onNodeWithTag(EpubTags.INK_AREA).performTouchInput {
            down(Offset(20f, 100f))
            moveTo(Offset(180f, 100f))
        }
        compose.waitForIdle()

        assertEquals("on the line", AndroidColor.RED, pixelOfPages(100, 100))
        assertEquals("away from it", AndroidColor.WHITE, pixelOfPages(100, 40))

        compose.onNodeWithTag(EpubTags.INK_AREA).performTouchInput {
            up()
            down(Offset(60f, 160f))
        }
        compose.waitForIdle()
        assertEquals("a dot where the pen only touched", AndroidColor.RED, pixelOfPages(60, 160))
    }

    @Test
    fun theHighlightersLineLetsThePageThroughWhileItIsDrawn() {
        drawOnPages(InkTool.MARKER, color = 0xFFFF0000.toInt())

        compose.onNodeWithTag(EpubTags.INK_AREA).performTouchInput {
            down(Offset(20f, 100f))
            moveTo(Offset(180f, 100f))
        }
        compose.waitForIdle()

        val onLine = pixelOfPages(100, 100)
        assertEquals(255, AndroidColor.red(onLine))
        assertTrue("paler than the ink itself: ${Integer.toHexString(onLine)}", AndroidColor.green(onLine) in 100..230)
    }

    @Test
    fun onTheBookScreenATapAtTheSideTurnsThePagesUnderAPictureTakenOfThem() {
        val library = InMemoryLibrary()
        val book = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 1L)
        runBlocking { library.add(book) }
        val storage = EpubStorage(library, InMemoryEpubLocations(), InMemoryTypography(), InMemoryBookmarks())
        val reader = EpubReaderViewModel(book.id, storage)
        val session = FakeEpubSession()
        val tools = EpubTools({ _, _ -> session }, EpubMarksViewModel(book.id, InMemoryEpubHighlights())) { }
        val fading = TurnChoice(TurnEffect.FADE) {}
        compose.setContent {
            CompositionLocalProvider(LocalTurnChoice provides fading) { EpubReaderScreen(reader, tools, onClose = {}) }
        }
        compose.waitForIdle()

        assertTrue(session.asked.tryEmit(PageAsk.Turn(Side.RIGHT)))
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()

        assertEquals(listOf(Side.RIGHT), session.turned)
        compose.onNodeWithTag(EpubTags.TURNING).assertDoesNotExist()
    }

    @Test
    fun whatAViewShowsIsCopiedFromItsWindowAndNothingWhenItHasNoWindowOrNoSize() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val view = FrameLayout(activity)
        activity.setContentView(view)
        view.layout(0, 0, 40, 30)

        val picture = runBlocking { pictureOf(view) }

        assertNotNull(picture)
        assertEquals(40 to 30, picture?.let { it.width to it.height })

        val context: Context = ApplicationProvider.getApplicationContext()
        assertNull("no window to copy from", runBlocking { pictureOf(View(context).apply { layout(0, 0, 40, 30) }) })
        assertNull("nothing to copy", runBlocking { pictureOf(View(activity)) })
    }

    private companion object {
        const val WIDTH = 400
    }
}
