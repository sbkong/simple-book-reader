package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.SignatureWarning
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.reader.ReaderScreen
import com.irochi.simplebookreader.app.reader.ReaderStorage
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ReaderTools
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Before a digitally signed PDF is annotated the reader is told the signature will not survive it. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class SignedPdfWarningTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val book = Book(BookId("b1"), "Contract", BookFormat.PDF, PageCount(3), 1L)
    private val pages = FakePages()

    private fun show(signed: Boolean) {
        pages.isSigned = signed
        runBlocking { library.add(book) }
        val storage = ReaderStorage(library, InMemoryReadingPositions(), InMemoryReadingLayouts(), InMemoryBookmarks())
        val tools = ReaderTools(
            openPages = { pages },
            onExport = { _, _ -> },
            deskFor = { book, file ->
                val scope = CoroutineScope(Dispatchers.Unconfined)
                AnnotationDesk(book.id, InMemoryJournal(), file, scope, InMemoryPens())
            },
        )
        val viewModel = ReaderViewModel(book.id, storage)
        compose.setContent { ReaderScreen(viewModel, tools, onClose = {}) }
        compose.waitForIdle()
    }

    /** Takes the tool in hand. Annotating begins with the pen, and choosing the tool in hand would put it down. */
    private fun take(tool: Tool) {
        val chip = compose.onNodeWithTag(AnnotateTags.tool(tool))
        val inHand = chip.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Selected) { false }
        if (!inHand) chip.performClick()
        compose.waitForIdle()
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun warning() = compose.onNodeWithText(context.getString(R.string.signed_title))

    private fun toolbar() = compose.onNodeWithTag(AnnotateTags.tool(Tool.PEN))

    @Test
    fun anOrdinaryBookIsAnnotatedWithoutAnyWarning() {
        show(signed = false)

        tap(AnnotateTags.TOGGLE)

        warning().assertDoesNotExist()
        toolbar().assertIsDisplayed()
    }

    @Test
    fun aSignedBookWarnsBeforeTheToolsComeOut() {
        show(signed = true)

        tap(AnnotateTags.TOGGLE)

        warning().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.signed_message)).assertIsDisplayed()
        toolbar().assertDoesNotExist()
    }

    @Test
    fun agreeingBringsTheToolsOutAndTheReaderIsNotAskedAgainWhileTheBookIsOpen() {
        show(signed = true)
        tap(AnnotateTags.TOGGLE)

        tap(AnnotateTags.SIGNED_CONTINUE)

        warning().assertDoesNotExist()
        toolbar().assertIsDisplayed()

        tap(AnnotateTags.DONE)
        tap(AnnotateTags.TOGGLE)

        warning().assertDoesNotExist()
        toolbar().assertIsDisplayed()
    }

    @Test
    fun decliningLeavesTheBookAloneAndTheNextTryAsksAgain() {
        show(signed = true)
        tap(AnnotateTags.TOGGLE)

        tap(AnnotateTags.SIGNED_CANCEL)

        warning().assertDoesNotExist()
        toolbar().assertDoesNotExist()

        tap(AnnotateTags.TOGGLE)

        warning().assertIsDisplayed()
    }

    @Test
    fun aSaveThatFailsIsSaidEvenAfterTheToolsArePutAwayAndCanBeTriedAgain() {
        show(signed = false)
        tap(AnnotateTags.TOGGLE)
        take(Tool.PEN)
        compose.onNodeWithTag(ReaderTags.PAGE).performTouchInput { swipeLeft() }
        pages.annotations.writable = false

        tap(AnnotateTags.DONE)

        toolbar().assertDoesNotExist()
        compose.onNodeWithTag(AnnotateTags.SAVE_FAILED).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.annotate_save_failed)).assertIsDisplayed()

        pages.annotations.writable = true
        tap(AnnotateTags.SAVE_RETRY)

        compose.onNodeWithTag(AnnotateTags.SAVE_FAILED).assertDoesNotExist()
        assertEquals(1, pages.annotations.inFile.size)
    }

    @Test
    fun theWarningIsAskedOnlyOfSignedBooksAndOnlyUntilTheReaderAgrees() {
        val warning = SignatureWarning()

        assertTrue(warning.allows(signed = false))
        assertFalse(warning.asking)

        assertFalse(warning.allows(signed = true))
        assertTrue(warning.asking)
        warning.decline()
        assertFalse(warning.asking)
        assertFalse("declining is not agreeing", warning.allows(signed = true))

        warning.agree()
        assertFalse(warning.asking)
        assertTrue(warning.allows(signed = true))
        assertFalse(warning.asking)
    }

    @Test
    fun agreeingIsToldToTheScreenAndAWarningThatStartsAgreedDoesNotAskAgain() {
        var told = 0
        val warning = SignatureWarning(agreed = false) { told++ }
        warning.allows(signed = true)
        warning.decline()
        assertEquals("declining is not told", 0, told)
        warning.allows(signed = true)
        warning.agree()
        assertEquals(1, told)

        // After the screen was turned, a new warning is made from what the screen remembered.
        val afterTurning = SignatureWarning(agreed = true)
        assertTrue(afterTurning.allows(signed = true))
        assertFalse(afterTurning.asking)
    }
}
