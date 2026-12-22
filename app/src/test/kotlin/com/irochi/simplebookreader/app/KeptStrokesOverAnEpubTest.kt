package com.irochi.simplebookreader.app

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.InkLaid
import com.irochi.simplebookreader.app.annotate.NothingInTheFile
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.onDarkPaper
import com.irochi.simplebookreader.app.epub.EpubDrawing
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.InkLook
import com.irochi.simplebookreader.app.epub.StrokesOnScreen
import com.irochi.simplebookreader.domain.annotation.EpubInk
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.InkScreen
import com.irochi.simplebookreader.domain.annotation.InkSpot
import com.irochi.simplebookreader.domain.annotation.LetterOnScreen
import com.irochi.simplebookreader.domain.annotation.LettersNow
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PageLying
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.asTiedStroke
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.Side
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What was drawn on an EPUB's pages is kept tied to letters, and drawn by a layer of the app's own
 * over the pages, where those letters stand just now.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-mdpi")
@RunWith(RobolectricTestRunner::class)
class KeptStrokesOverAnEpubTest {
    @get:Rule
    val compose = createComposeRule()

    private val place = EpubLocation("{\"href\":\"c1.xhtml\"}", 0.1f)
    private val red = InkColor(0xFFD32F2F.toInt())

    /** A level line from 40 pixels right of its letter to 140, 10 above it, when the text is 20 pixels. */
    private fun line(id: String) =
        EpubInk(id, place, listOf(InkSpot(2f, -0.5f), InkSpot(7f, -0.5f)), red, 0.3f, false, 1)

    private val pages = FakeInkPages()

    /** The letter of every stroke stands at [left], [top]; the page is scrolled [scrolled] pixels. */
    private fun standingAt(left: Float, top: Float, scrolled: Float = 0f, textSize: Float = 20f) {
        pages.standing = { places ->
            val lying = PageLying(scrolled, SCREEN.width.toFloat(), SCREEN.height.toFloat(), textSize, 5000f)
            LettersNow(places.map { LetterOnScreen(it, left, top, textSize) }, lying)
        }
    }

    private fun onScreen(vararg lines: EpubInk) = StrokesOnScreen(pages, betweenAsks = 0).apply {
        kept = lines.map { it.asTiedStroke() }
        size = SCREEN
    }

    /** Where the first stroke shown begins and ends, in pixels of the screen. */
    private fun StrokesOnScreen.firstLine(): List<Pair<Float, Float>> =
        shown.first().shown.stroke.points.map(checkNotNull(screen)::pixelOf)

    @Test
    fun strokesArePutWhereTheirLettersStandOnceThePagesGiveTheSameAnswerTwice() = runTest {
        standingAt(100f, 200f)
        val inked = onScreen(line("a"))

        inked.settle()

        assertEquals(InkScreen(1000f, 600f), inked.screen)
        assertEquals(listOf("a"), inked.shown.map { it.kept.id })
        val (from, to) = inked.firstLine()
        assertEquals(140f, from.first, 0.1f)
        assertEquals(190f, from.second, 0.1f)
        assertEquals(240f, to.first, 0.1f)
        assertEquals("asked, and asked again to be sure", 2, pages.asksForLetters)
    }

    @Test
    fun whileThePagesAreStillComingToRestTheyAreAskedUntilTheyStandStill() = runTest {
        var asked = 0
        // The letter is on its way from 400 to 100 and is there at the third asking.
        pages.standing = { places ->
            val left = if (++asked < 3) 400f - asked * 100f else 100f
            LettersNow(places.map { LetterOnScreen(it, left, 200f, 20f) }, PageLying(0f, 1000f, 600f, 20f, 5000f))
        }
        val inked = onScreen(line("a"))

        inked.settle()

        assertEquals(140f, inked.firstLine().first().first, 0.1f)
        assertEquals(4, pages.asksForLetters)
    }

    @Test
    fun afterATurnTheCallerIsSureThePagesHaveComeToRestAndOneAnswerIsEnough() = runTest {
        standingAt(100f, 200f)
        val inked = onScreen(line("a"))
        inked.settle()
        pages.asksForLetters = 0

        inked.unsettle()
        assertTrue("turned, nothing stays where it no longer belongs", inked.shown.isEmpty())
        standingAt(100f - SCREEN.width, 200f, scrolled = SCREEN.width.toFloat())
        inked.settle(sure = true)

        assertEquals(1, pages.asksForLetters)
        val left = inked.firstLine().first().first
        assertEquals("the stroke has gone a screen across with its letter", 140f - SCREEN.width, left, 0.1f)
    }

    @Test
    fun pagesAskedRightAfterATurnMayAnswerAsTheyLayBeforeAndThenNothingIsPutUntilTheyHaveTurned() = runTest {
        standingAt(100f, 200f)
        val inked = onScreen(line("a"))
        inked.settle()
        val before = inked.firstLine()

        // Told to turn, the pages go in their own time: asked at once, they still say where the letters stood.
        inked.unsettle()
        inked.settle(sure = true)
        assertTrue("the line is not put back where it was", inked.shown.isEmpty())
        assertEquals("and it is told that the strokes wait for the pages", 1, inked.early)

        // They have turned, and say so: whoever keeps the strokes in step asks again.
        standingAt(100f - SCREEN.width, 200f, scrolled = SCREEN.width.toFloat())
        inked.settle()
        val now = inked.firstLine().first().first
        assertEquals("the line went a screen left with its letter", before.first().first - SCREEN.width, now, 0.5f)
        assertEquals(1, inked.early)
    }

    @Test
    fun strokesLeftOffForPagesThatHadNotTurnedComeBackShouldThePagesNeverSayWhereTheyAre() = runTest {
        standingAt(100f, 200f)
        val inked = onScreen(line("a"))
        inked.settle()
        val asked = pages.asksForLetters
        inked.backShouldThePagesNotSay(after = 600)
        assertEquals("nothing was left off: nothing is asked", asked, pages.asksForLetters)

        inked.unsettle()
        inked.settle(sure = true)
        assertTrue(inked.shown.isEmpty())
        inked.backShouldThePagesNotSay(after = 600)
        assertEquals("the line is back where its letter stands", 140f, inked.firstLine().first().first, 0.5f)

        val then = pages.asksForLetters
        inked.backShouldThePagesNotSay(after = 600)
        assertEquals("already on screen, they are not asked again", then, pages.asksForLetters)
    }

    @Test
    fun aStrokeWhoseLetterHasNoPlaceOrThatLiesOffThePageIsNotShownAndPagesThatCannotTellShowNothing() = runTest {
        val inked = onScreen(line("here"), line("elsewhere"))
        pages.standing = { places ->
            val letters = listOf(LetterOnScreen(places[0], 100f, 200f, 20f), null)
            LettersNow(letters, PageLying(0f, 1000f, 600f, 20f, 5000f))
        }
        inked.settle()
        assertEquals(listOf("here"), inked.shown.map { it.kept.id })

        standingAt(left = 9000f, top = 200f)
        inked.settle()
        assertTrue("three screens away is off the page", inked.shown.isEmpty())

        pages.standing = { null }
        inked.settle()
        assertTrue(inked.shown.isEmpty())
    }

    @Test
    fun untilThePagesHaveASizeNothingIsAskedOfThem() = runTest {
        standingAt(100f, 200f)
        val inked = StrokesOnScreen(pages, betweenAsks = 0).apply { kept = listOf(line("a").asTiedStroke()) }

        inked.settle()

        assertEquals(0, pages.asksForLetters)
        assertNull(inked.screen)
    }

    @Test
    fun aPictureOfTheStrokesIsPaintedTheSizeOfThePagesForATurnToCarry() = runTest {
        standingAt(100f, 200f)
        val inked = onScreen(line("a"), line("m").copy(seeThrough = true, color = InkColor(0x59FFEB3B)))
        assertNull("nothing shown, nothing to carry", inked.inkOver())
        inked.settle()
        assertNull("and no picture without the look it is painted in", inked.inkOver())

        inked.look = InkLook(Paper.LIGHT, Density(1f))
        val light = checkNotNull(inked.inkOver())
        inked.look = InkLook(Paper.DARK, Density(1f))
        val dark = checkNotNull(inked.inkOver())

        assertEquals(BlendMode.Multiply, light.marks)
        assertEquals(BlendMode.Screen, dark.marks)
        val solid = checkNotNull(light.picture.solid).asAndroidBitmap()
        assertEquals(SCREEN.width to SCREEN.height, solid.width to solid.height)
        assertTrue("the pen's line is in it where it lies on screen", isRed(solid.getPixel(190, 190)))
        assertEquals(0, android.graphics.Color.alpha(solid.getPixel(190, 300)))
        assertNotNull("what marks is painted apart, to be laid on the pages its own way", light.picture.marking)
    }

    @Test
    fun overPagesAlreadyInTheirLookALineThatCoversTakesItsColourOnDarkPaperAndWhatMarksIsScreened() {
        val dot = Stroke(listOf(PagePoint(0.4f, 0.5f)), InkColor(BLACK), 0.01f, PenKind.PEN)
        val pen = PageAnnotation.Ink(InkScreen.PAGE, dot)
        val marker = pen.copy(stroke = pen.stroke.copy(color = InkColor(0x59FFEB3B), kind = PenKind.MARKER))
        val over = InkLaid.OVER_A_PAGE_IN_ITS_LOOK

        val onDark = over.asDrawnOn(Paper.DARK, listOf(pen, marker))

        assertEquals(onDarkPaper(BLACK), (onDark[0] as PageAnnotation.Ink).stroke.color.argb)
        assertEquals("what marks keeps its colour", marker, onDark[1])
        assertEquals(listOf(pen, marker), over.asDrawnOn(Paper.LIGHT, listOf(pen, marker)))
        assertEquals(listOf(pen, marker), over.asDrawnOn(Paper.SEPIA, listOf(pen, marker)))
        assertEquals(BlendMode.Screen, over.marks(Paper.DARK))
        assertEquals(BlendMode.Multiply, over.marks(Paper.SEPIA))
        // With its page, a book with pages, nothing is different from before.
        assertEquals(BlendMode.Multiply, InkLaid.WITH_ITS_PAGE.marks(Paper.DARK))
        assertEquals(pen, InkLaid.WITH_ITS_PAGE.asDrawnOn(Paper.DARK, listOf(pen)).single())
    }

    private val library = InMemoryLibrary()
    private val strokes = InMemoryTiedStrokes()
    private val book = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 1L)
    private val session = FakeEpubSession()

    private fun showBook() {
        runBlocking { library.add(book) }
        val storage = EpubStorage(library, InMemoryEpubLocations(), InMemoryTypography(), InMemoryBookmarks())
        val marks = EpubMarksViewModel(book.id, InMemoryEpubHighlights())
        val drawing = EpubDrawing(strokes, InMemoryPens(), { id, journal, pens ->
            AnnotationDesk(id, journal, NothingInTheFile, CoroutineScope(Dispatchers.Unconfined), pens)
        })
        val reader = EpubReaderViewModel(book.id, storage)
        val tools = EpubTools({ _, _ -> session }, marks, drawing) { }
        compose.setContent { EpubReaderScreen(reader, tools, onClose = {}) }
        compose.waitForIdle()
    }

    private fun keptInk(): Bitmap {
        compose.mainClock.advanceTimeBy(SETTLES_MILLIS)
        compose.waitForIdle()
        return compose.onNodeWithTag(EpubTags.KEPT_INK).captureToImage().asAndroidBitmap()
    }

    private fun isRed(colour: Int) =
        android.graphics.Color.red(colour) > 180 && android.graphics.Color.green(colour) < 90

    private fun reds(picture: Bitmap): Int =
        (0 until picture.height).sumOf { y -> (0 until picture.width).count { x -> isRed(picture.getPixel(x, y)) } }

    @Test
    fun aLineKeptInTheBookIsDrawnOverThePagesWhereItsLetterStandsAndGoesWithItWhenThePagesMove() {
        strokes.kept.value = listOf(line("a").asTiedStroke())
        session.ink.standing = { places ->
            LettersNow(places.map { LetterOnScreen(it, 100f, 200f, 20f) }, PageLying(0f, 1280f, 700f, 20f, 5000f))
        }
        showBook()
        assertTrue(session.moves.tryEmit(place))

        val drawn = keptInk()
        assertTrue("the line is drawn: ${reds(drawn)}", reds(drawn) > LINE_AT_LEAST)
        assertTrue("forty pixels right of its letter and ten above", isRed(drawn.getPixel(190, 190)))

        // The pages turn: the letter is a screen away, and so is the line.
        session.ink.standing = { places ->
            LettersNow(
                places.map { LetterOnScreen(it, 100f - 1280f, 200f, 20f) },
                PageLying(1280f, 1280f, 700f, 20f, 5000f),
            )
        }
        assertTrue(session.moves.tryEmit(place.copy(progress = 0.2f)))
        assertEquals("nothing of it is left on this screen", 0, reds(keptInk()))
    }

    private companion object {
        val SCREEN = IntSize(1000, 600)
        const val BLACK = 0xFF000000.toInt()
        const val LINE_AT_LEAST = 100
        const val SETTLES_MILLIS = 200L
        const val BACK_AFTER_MILLIS = 1_000L
    }
    @Test
    fun turnedFromTheDrawingBarTheLinesLieWhereTheNewPagesHaveThemBeforeThePagesSayWhereTheyAre() {
        strokes.kept.value = listOf(line("a").asTiedStroke())
        session.ink.standing = { places ->
            LettersNow(places.map { LetterOnScreen(it, 100f, 200f, 20f) }, PageLying(0f, 1280f, 700f, 20f, 5000f))
        }
        showBook()
        assertTrue(session.moves.tryEmit(place))
        assertTrue(reds(keptInk()) > LINE_AT_LEAST)
        compose.onNodeWithTag(EpubTags.INK).performClick()

        // On the pages turned to, the letter stands elsewhere.
        session.ink.standing = { places ->
            LettersNow(places.map { LetterOnScreen(it, 300f, 400f, 20f) }, PageLying(1280f, 1280f, 700f, 20f, 5000f))
        }
        compose.onNodeWithContentDescription(turnRight).performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(listOf(Side.RIGHT), session.turned)
        compose.mainClock.advanceTimeBy(SETTLES_MILLIS)
        compose.waitForIdle()
        val drawn = compose.onNodeWithTag(EpubTags.INK_AREA).captureToImage().asAndroidBitmap()
        assertFalse("nothing is left where the line lay on the pages before", isRed(drawn.getPixel(190, 190)))
        assertTrue("it lies by its letter already, and the pages have said nothing", isRed(drawn.getPixel(390, 390)))
    }

    @Test
    fun sentToAnotherPlaceOfTheBookTheLinesGoAtOnceAndComeBackShouldThePagesNeverSayTheyMoved() {
        strokes.kept.value = listOf(line("a").asTiedStroke())
        session.ink.standing = { places ->
            LettersNow(places.map { LetterOnScreen(it, 100f, 200f, 20f) }, PageLying(0f, 1280f, 700f, 20f, 5000f))
        }
        showBook()
        assertTrue(session.moves.tryEmit(place))
        assertTrue(reds(keptInk()) > LINE_AT_LEAST)

        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag(BookTags.PROGRESS_SLIDER).performSemanticsAction(SemanticsActions.SetProgress) {
            check(it(0.8f))
        }
        compose.mainClock.advanceTimeByFrame()
        compose.mainClock.advanceTimeByFrame()

        assertEquals(listOf(0.8f), session.wentToProgress)
        val left = compose.onNodeWithTag(EpubTags.KEPT_INK).captureToImage().asAndroidBitmap()
        assertEquals("the pages have not yet said where they are, and the line is gone already", 0, reds(left))

        // The pages were already there, and say nothing: the line is not lost for that.
        compose.mainClock.advanceTimeBy(BACK_AFTER_MILLIS)
        compose.mainClock.autoAdvance = true
        assertTrue("it is back where it was", reds(keptInk()) > LINE_AT_LEAST)
    }

    private val turnRight: String
        get() = ApplicationProvider.getApplicationContext<Context>().getString(R.string.annotate_next_page)

}
