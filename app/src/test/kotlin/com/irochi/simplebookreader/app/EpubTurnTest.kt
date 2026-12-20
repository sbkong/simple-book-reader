package com.irochi.simplebookreader.app

import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.InkPicture
import com.irochi.simplebookreader.app.common.LocalPaper
import com.irochi.simplebookreader.app.common.LocalTurnChoice
import com.irochi.simplebookreader.app.common.TurnChoice
import com.irochi.simplebookreader.app.common.onDarkPaper
import com.irochi.simplebookreader.app.common.sheet
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.EpubTurn
import com.irochi.simplebookreader.app.epub.InkHand
import com.irochi.simplebookreader.app.epub.InkOver
import com.irochi.simplebookreader.app.epub.InkOverlay
import com.irochi.simplebookreader.app.epub.InkState
import com.irochi.simplebookreader.app.epub.InkTurned
import com.irochi.simplebookreader.app.epub.LineLook
import com.irochi.simplebookreader.app.epub.PagesPictured
import com.irochi.simplebookreader.app.epub.InkTool
import com.irochi.simplebookreader.app.epub.TurnCurtain
import com.irochi.simplebookreader.app.epub.TurnStage
import com.irochi.simplebookreader.app.epub.inkOn
import com.irochi.simplebookreader.app.epub.pictureOf as viewPicture
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.Nib
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.OpenPages
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Paper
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
    private var open = OpenPages()

    /** The page the pretend engine is on. Each page is drawn in a colour of its own. */
    private var page = 5

    /** Whether the engine's pages change when it is told to turn them, and whether they can be drawn. */
    private var pagesCome = true
    private var drawable = true
    private val turn = EpubTurn()

    private fun pictureOf(page: Int): ImageBitmap =
        ImageBitmap(8, 4).also { it.asAndroidBitmap().eraseColor(AndroidColor.rgb(page * 20, 0, 0)) }

    private fun picture(): ImageBitmap? = pictureOf(page).takeIf { drawable }.also { taken++ }

    private fun go(side: Side): Boolean {
        if (side in noPagesToward) return false
        went += side
        if (pagesCome) page += if (side == Side.RIGHT) 1 else -1
        return true
    }

    /** How many pictures were taken of the pages, and how many had been whenever the screen was told to show them. */
    private var taken = 0
    private val shownAnewAfter = mutableListOf<Int>()

    /** What is drawn over the pages, as the picture a turn carries; and the pages it was put in place for. */
    private var drawnOver: InkOver? = null
    private val settledOn = mutableListOf<Int>()

    /** A picture of ink as large as the pages' own, with a green band across its middle rows. */
    private fun greenBand(): InkOver {
        val band = ImageBitmap(8, 4)
        (0 until 8).forEach { x -> (1..2).forEach { y -> band.asAndroidBitmap().setPixel(x, y, AndroidColor.GREEN) } }
        return InkOver(InkPicture(emptyList(), IntSize(8, 4), marking = null, solid = band), BlendMode.Multiply)
    }

    private fun start() {
        val stage = TurnStage(
            effect = { effect },
            width = { WIDTH },
            picture = PagesPictured(::picture) { shownAnewAfter += taken },
            go = ::go,
            open = { open },
            ink = InkTurned({ drawnOver }) { settledOn += page },
        )
        compose.setContent {
            LaunchedEffect(Unit) { turn.follow(asks, stage) }
            Box(Modifier.size(100.dp).testTag("pages")) { TurnCurtain(turn, WIDTH) }
        }
        compose.waitForIdle()
    }

    private fun ask(vararg asked: PageAsk) {
        asked.forEach { assertTrue(asks.tryEmit(it)) }
        compose.waitForIdle()
    }

    private fun curtain() = compose.onNodeWithTag(EpubTags.TURNING)

    private fun look() = checkNotNull(turn.look()) { "no turn is under way" }

    private fun lifted() = look().leaving.first().lifted

    @Test
    fun aTapAtASideTurnsThePagesUnderAPictureOfTheOldOnesWhichLiftsOffThePictureOfTheNew() {
        start()
        compose.mainClock.autoAdvance = false

        assertTrue(asks.tryEmit(PageAsk.Turn(Side.RIGHT)))
        compose.mainClock.advanceTimeBy(200)

        assertEquals(listOf(Side.RIGHT), went)
        curtain().assertExists()
        assertNotNull("the pages arriving have had their picture taken", turn.arriving)
        assertTrue("part of the way: ${lifted()}", lifted() > 5f && lifted() < 90f)
        assertEquals("one page lifts about the edge it is bound at", 0f, look().leaving.single().hinge)
        val seen = compose.onNodeWithTag("pages").captureToImage().asAndroidBitmap()
        // Page 5 is drawn with 100 of red and page 6 with 120; each is a little darker in the other's shade.
        val uncovered = AndroidColor.red(seen.getPixel(98, 50))
        assertTrue("the new page shows where the old one has lifted: $uncovered", uncovered in 105..120)
        val stillOver = AndroidColor.red(seen.getPixel(1, 50))
        assertTrue("the old page still lies by the edge it is bound at: $stillOver", stillOver in 80..100)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        curtain().assertDoesNotExist()
        assertNull(turn.look())
    }

    @Test
    fun whereTheBookLiesOpenAtTwoPagesTheRightOneGoesOverTheSpineAndComesDownOnTheLeft() {
        open = OpenPages(across = 2, forward = Side.RIGHT)
        start()
        compose.mainClock.autoAdvance = false

        assertTrue(asks.tryEmit(PageAsk.Turn(Side.RIGHT)))
        compose.mainClock.advanceTimeBy(150)

        assertEquals(2, look().leaving.size)
        assertFalse("first the old right page lifts", look().arrivingOnTop)
        assertTrue(look().leaving[1].lifted > 0f)
        assertEquals(0f, look().leaving[0].lifted)

        compose.mainClock.advanceTimeBy(200)
        assertTrue("then its other side comes down as the new left page", look().arrivingOnTop)
        assertEquals(1f, look().arriving[0].hinge)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        curtain().assertDoesNotExist()
    }

    @Test
    fun whatIsDrawnOverThePagesTurnsWithThemAndIsPutInPlaceForTheNewPagesBeforeTheyAreShown() {
        drawnOver = greenBand()
        start()
        compose.mainClock.autoAdvance = false

        assertTrue(asks.tryEmit(PageAsk.Turn(Side.RIGHT)))
        compose.mainClock.advanceTimeBy(200)

        assertEquals("put in place once, when the engine had turned to the next page", listOf(6), settledOn)
        assertNotNull("the pages left keep what was drawn over them", turn.leavingInk)
        assertNotNull("and the pages arriving come with theirs", turn.arrivingInk)
        val seen = compose.onNodeWithTag("pages").captureToImage().asAndroidBitmap()
        val across = AndroidColor.green(seen.getPixel(98, 50))
        assertTrue("the band lies over the picture of the pages: $across", across > 200)
        assertTrue("and not where it is not drawn", AndroidColor.green(seen.getPixel(98, 5)) < 50)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        assertNull("the turn over, nothing is held", turn.leavingInk)
        assertNull(turn.arrivingInk)
    }

    @Test
    fun withoutAnEffectWhatIsDrawnOverThePagesFollowsAtOnceAndWhereNoPagesLieItStays() {
        effect = TurnEffect.NONE
        drawnOver = greenBand()
        noPagesToward = setOf(Side.LEFT)
        start()

        ask(PageAsk.Turn(Side.LEFT))
        assertEquals("no pages that way: nothing has moved", emptyList<Int>(), settledOn)

        ask(PageAsk.Turn(Side.RIGHT))
        assertEquals(listOf(6), settledOn)
        assertNull(turn.leavingInk)
    }

    @Test
    fun aFingerThatTurnsThePagesWithNoPictureHeldHasWhatIsDrawnFollowToo() {
        drawable = false
        start()

        ask(PageAsk.Released(-200f))

        assertEquals(listOf(Side.RIGHT), went)
        assertEquals(listOf(6), settledOn)
    }

    @Test
    fun onceThePicturesOfATurnAreTakenTheScreenIsToldToShowThePagesAnewAndNoPictureIsTakenAfterThat() {
        start()

        ask(PageAsk.Turn(Side.RIGHT))

        assertEquals(listOf(Side.RIGHT), went)
        assertTrue("pictures were taken: $taken", taken >= 2)
        assertEquals("told once, after the last picture", listOf(taken), shownAnewAfter)
    }

    @Test
    fun pagesPutBackWhereTheyWereAreShownAnewOnceMoreAfterTheirPicturesAndPagesThatNeverComeAreToo() {
        start()

        ask(PageAsk.Pulled(-30f), PageAsk.Released(40f))
        assertEquals(listOf(Side.RIGHT, Side.LEFT), went)
        assertEquals(2, shownAnewAfter.size)
        assertEquals("no picture after the last telling", taken, shownAnewAfter.last())

        pagesCome = false
        ask(PageAsk.Turn(Side.RIGHT))
        assertEquals(3, shownAnewAfter.size)
        assertEquals(taken, shownAnewAfter.last())
    }

    @Test
    fun withoutAnEffectNoPictureIsTakenOfThePagesAndTheScreenNeedsNoTelling() {
        effect = TurnEffect.NONE
        start()

        ask(PageAsk.Turn(Side.RIGHT), PageAsk.Pulled(-30f), PageAsk.Released(-200f))

        assertEquals(listOf(Side.RIGHT, Side.RIGHT), went)
        assertEquals(0, taken)
        assertTrue(shownAnewAfter.isEmpty())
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
        assertNull(turn.leaving)

        drawable = false
        ask(PageAsk.Turn(Side.LEFT))
        assertEquals(listOf(Side.LEFT), went)
        assertNull(turn.leaving)
    }

    @Test
    fun whenThePagesToldToTurnDoNotComeInAFifthOfASecondTheyAreLeftToComeWithoutAnEffect() {
        pagesCome = false
        start()

        ask(PageAsk.Turn(Side.RIGHT))
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()

        assertEquals(listOf(Side.RIGHT), went)
        curtain().assertDoesNotExist()
        assertNull(turn.look())
    }

    @Test
    fun thePagesFollowAFingerAndFarEnoughTheTurnIsFinished() {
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
        curtain().assertDoesNotExist()
        assertEquals(5, page)

        ask(PageAsk.Pulled(120f), PageAsk.Released(-120f))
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
    private fun drawOnPages(tool: InkTool, color: Int, paper: Paper = Paper.LIGHT) {
        val thick = Nib(InkColor(color), size = 100)
        val pens = Pens().with(PenKind.PEN, thick).with(PenKind.HIGHLIGHTER, thick)
        val hand = InkHand(onLine = {}, onRub = { _, _, _ -> }, onTurn = {})
        compose.setContent {
            val ground = if (paper == Paper.DARK) Color.Black else Color.White
            CompositionLocalProvider(LocalPaper provides paper) {
                Box(Modifier.size(200.dp).background(ground).testTag("pages")) {
                    InkOverlay(InkState(on = true, tool = tool, pens = pens), hand)
                }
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

        // Laid on the page as the kept line will be: the paper takes the colour whole, and it is no paler meanwhile.
        assertEquals(AndroidColor.RED, pixelOfPages(100, 100))
    }

    @Test
    fun onDarkPagesTheLineUnderThePenHasTheColourItWillBeKeptInAndAHighlighterLeavesLightLettersLight() {
        drawOnPages(InkTool.PEN, color = AndroidColor.BLACK, paper = Paper.DARK)
        compose.onNodeWithTag(EpubTags.INK_AREA).performTouchInput {
            down(Offset(20f, 100f))
            moveTo(Offset(180f, 100f))
        }
        compose.waitForIdle()
        assertEquals("black ink is seen light on dark paper", onDarkPaper(AndroidColor.BLACK), pixelOfPages(100, 100))

        val red = LineLook(AndroidColor.RED, 8f, seeThrough = true)
        assertEquals(BlendMode.Screen, red.inkOn(Paper.DARK).blend)
        assertEquals(BlendMode.Multiply, red.inkOn(Paper.SEPIA).blend)
        assertEquals(Color(AndroidColor.RED), red.inkOn(Paper.DARK).color)
        assertEquals(BlendMode.SrcOver, red.copy(seeThrough = false).inkOn(Paper.LIGHT).blend)
    }

    @Test
    fun theLineUnderThePenGoesAsSoonAsTheKeptLinesOnThePagesHaveChanged() {
        var kept by mutableStateOf(0)
        val thick = Nib(InkColor(AndroidColor.RED), size = 100)
        val hand = InkHand(onLine = {}, onRub = { _, _, _ -> }, onTurn = {})
        compose.setContent {
            Box(Modifier.size(200.dp).background(Color.White).testTag("pages")) {
                InkOverlay(InkState(on = true, pens = Pens().with(PenKind.PEN, thick)), hand, kept)
            }
        }
        compose.onNodeWithTag(EpubTags.INK_AREA).performTouchInput {
            down(Offset(20f, 100f))
            moveTo(Offset(180f, 100f))
        }
        compose.waitForIdle()
        compose.onNodeWithTag(EpubTags.INK_AREA).performTouchInput { up() }
        compose.waitForIdle()
        assertEquals("lifted, the line stays for the pages to take over", AndroidColor.RED, pixelOfPages(100, 100))

        kept = 1
        compose.waitForIdle()

        assertEquals("the pages show it themselves now", AndroidColor.WHITE, pixelOfPages(100, 100))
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
    fun whatAViewShowsIsDrawnIntoAPictureAndThereIsNoneOfAViewWithNoSizeOrNothingToShow() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val pages = FrameLayout(context).apply { setBackgroundColor(AndroidColor.WHITE) }
        pages.addView(View(context).apply { setBackgroundColor(AndroidColor.BLUE) }, FrameLayout.LayoutParams(20, 30))
        pages.measure(exactly(40), exactly(30))
        pages.layout(0, 0, 40, 30)

        val picture = checkNotNull(viewPicture(pages))

        assertEquals(40 to 30, picture.width to picture.height)
        assertEquals(AndroidColor.BLUE, picture.asAndroidBitmap().getPixel(5, 5))
        assertEquals(AndroidColor.WHITE, picture.asAndroidBitmap().getPixel(35, 5))

        assertNull("nothing to draw on", viewPicture(View(context)))
        val empty = View(context).apply { setBackgroundColor(AndroidColor.WHITE) }
        empty.layout(0, 0, 40, 30)
        assertNull("a view that shows one colour all over was not drawn", viewPicture(empty))
    }

    private fun exactly(pixels: Int) = View.MeasureSpec.makeMeasureSpec(pixels, View.MeasureSpec.EXACTLY)

    private companion object {
        const val WIDTH = 400
    }
}
