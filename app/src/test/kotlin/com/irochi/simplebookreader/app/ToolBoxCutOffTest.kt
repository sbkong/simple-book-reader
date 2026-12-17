package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.annotation.Pens
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A tool box with more tools than the screen has room for says so where it is cut off: a small
 * arrow at that end, as a row of tabs has, and none at an end it has been scrolled to.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w400dp-h600dp-xhdpi")
@RunWith(RobolectricTestRunner::class)
class ToolBoxCutOffTest {
    @get:Rule
    val compose = createComposeRule()

    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 1L)
    private val storage =
        ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
    private val pens = InMemoryPens()
    private val tools = ReaderTools(
        openPages = { FakePages() },
        onExport = { },
        deskFor = { book, file ->
            AnnotationDesk(book.id, InMemoryJournal(), file, CoroutineScope(Dispatchers.Unconfined), pens)
        },
    )

    /** The book with its tool box out at [side], the arrows of more drawn in a colour nothing else on it has. */
    private fun show(side: BoxSide) {
        pens.kept.value = Pens().let { it.copy(more = it.more.copy(side = side)) }
        runBlocking { library.add(book) }
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent {
            MaterialTheme(colorScheme = lightColorScheme(onSurfaceVariant = Color.Magenta)) {
                ReaderScreen(viewModel, tools, onClose = {})
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()
    }

    private fun box(): Bitmap = compose.onNodeWithTag(AnnotateTags.TOOL_BOX).captureToImage().asAndroidBitmap()

    /** Scrolls the tools as far as they go, past the last of them to the very end of the box. */
    private fun toTheEnd() {
        val tools = hasScrollAction() and hasAnyAncestor(hasTestTag(AnnotateTags.TOOL_BOX))
        compose.onNode(tools).performSemanticsAction(SemanticsActions.ScrollBy) { by -> check(by(FAR, FAR)) }
        compose.waitForIdle()
    }

    /** Whether the picture has the arrow's colour near its beginning, and near its end, [upright] being down it. */
    private fun arrows(picture: Bitmap, upright: Boolean): Pair<Boolean, Boolean> {
        val long = if (upright) picture.height else picture.width
        val across = if (upright) picture.width else picture.height
        fun pixel(far: Int, over: Int) = if (upright) picture.getPixel(over, far) else picture.getPixel(far, over)
        fun marked(along: IntRange) = along.any { far -> (0 until across).any { over -> isArrow(pixel(far, over)) } }
        return marked(0 until BAND) to marked(long - BAND until long)
    }

    private fun isArrow(pixel: Int): Boolean {
        val green = android.graphics.Color.green(pixel)
        return android.graphics.Color.red(pixel) - green > CLEAR && android.graphics.Color.blue(pixel) - green > CLEAR
    }

    @Test
    fun aToolBoxLyingAlongTheTopAndCutOffSaysThereAreMoreToolsAtTheEndTheyAreAt() {
        show(BoxSide.TOP)
        assertEquals("more to the right only", false to true, arrows(box(), upright = false))

        toTheEnd()
        assertEquals("scrolled to its end: more to the left only", true to false, arrows(box(), upright = false))
    }

    @Test
    fun aToolBoxStandingAtTheSideAndCutOffSaysSoAtItsTopAndBottom() {
        show(BoxSide.LEFT)
        assertEquals("more below only", false to true, arrows(box(), upright = true))

        toTheEnd()
        assertEquals("scrolled to its end: more above only", true to false, arrows(box(), upright = true))
    }

    private companion object {
        /** As far in from an end as an arrow is looked for, in pixels: the arrow is 5dp in and 5dp long. */
        const val BAND = 28

        /** How much stronger than its green a pixel's red and blue are where the arrow is drawn. */
        const val CLEAR = 60
        const val FAR = 10_000f
    }
}
