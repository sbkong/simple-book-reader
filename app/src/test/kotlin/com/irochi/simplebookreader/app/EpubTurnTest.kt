package com.irochi.simplebookreader.app

import android.app.Activity
import android.content.Context
import android.graphics.Color as AndroidColor
import android.view.View
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.sheet
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.EpubTurn
import com.irochi.simplebookreader.app.epub.TurnCurtain
import com.irochi.simplebookreader.app.epub.TurnStage
import com.irochi.simplebookreader.app.epub.pictureOf
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Sheet
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TurnEffect
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
        assertTrue("part of the way: ${lifted()}", lifted() > 5f && lifted() < 90f)
        assertEquals("hinged away from the side turned to", 0f, turn.look().leaving.single().hinge)

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        curtain().assertDoesNotExist()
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
