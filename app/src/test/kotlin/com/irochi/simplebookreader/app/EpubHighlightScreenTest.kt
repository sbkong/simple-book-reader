package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderScreen
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.epub.EpubStorage
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.EpubTools
import com.irochi.simplebookreader.app.epub.MarkStamp
import com.irochi.simplebookreader.app.epub.NotesExport
import com.irochi.simplebookreader.app.epub.NotesRequest
import com.irochi.simplebookreader.app.epub.NotesResult
import com.irochi.simplebookreader.app.epub.message
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.EpubLocation
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h800dp")
class EpubHighlightScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val highlights = InMemoryEpubHighlights()
    private val book = Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 1L)
    private val session = FakeEpubSession()
    private val asked = mutableListOf<NotesRequest>()
    private val early = EpubLocation("c1.xhtml", 0.12f)
    private val late = EpubLocation("c2.xhtml", 0.8f)
    private val kept = EpubHighlight("kept", late, "words marked before", HighlightColor.BLUE, "an old note", "Two", 1L)

    private fun show(vararg already: EpubHighlight) {
        runBlocking {
            library.add(book)
            already.forEach { highlights.add(book.id, it) }
        }
        val storage = EpubStorage(library, InMemoryEpubLocations(), InMemoryTypography(), InMemoryBookmarks())
        val marks = EpubMarksViewModel(book.id, highlights, MarkStamp(newId = { "new" }, now = { 9L }))
        val tools = EpubTools({ _, _ -> session }, marks) { asked += it }
        val reader = EpubReaderViewModel(book.id, storage)
        compose.setContent { EpubReaderScreen(reader, tools, onClose = {}) }
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    private fun openAnnotationList() {
        compose.onNodeWithTag(BookTags.CONTENTS).performClick()
        compose.onNodeWithText(text(R.string.book_annotations)).performClick()
        compose.waitForIdle()
    }

    private fun chooseFromNotesMenu(option: Int) {
        compose.onNodeWithTag(EpubTags.NOTES_MENU).performClick()
        compose.onNodeWithText(text(option)).performClick()
        compose.waitForIdle()
    }

    @Test
    fun highlightsKeptForTheBookAreDrawnOnItsPages() {
        show(kept)

        assertEquals(listOf(kept), session.drawn.last())
    }

    @Test
    fun wordsTheReaderHighlightsAreKeptAndDrawn() {
        show()

        session.marks.tryEmit(MarkedText(early, "freshly marked words", "One", wantsNote = false))
        compose.waitForIdle()

        val made = EpubHighlight("new", early, "freshly marked words", HighlightColor.YELLOW, null, "One", 9L)
        assertEquals(listOf(made), highlights.kept(book.id))
        assertEquals(listOf(made), session.drawn.last())
        compose.onNodeWithText(text(R.string.highlight_title)).assertDoesNotExist()
    }

    @Test
    fun askingForANoteOpensTheHighlightAndTheNoteIsKeptWhenDone() {
        show()

        session.marks.tryEmit(MarkedText(early, "freshly marked words", null, wantsNote = true))
        compose.waitForIdle()
        compose.onNodeWithText("freshly marked words").assertIsDisplayed()
        compose.onNodeWithTag(EpubTags.HIGHLIGHT_NOTE).performTextInput("my thought")
        compose.onNodeWithText(text(R.string.highlight_done)).performClick()
        compose.waitForIdle()

        assertEquals("my thought", highlights.kept(book.id).single().note)
        compose.onNodeWithText(text(R.string.highlight_title)).assertDoesNotExist()
    }

    @Test
    fun aTappedHighlightShowsItsNoteAndColourAndCanBeRecoloured() {
        show(kept)

        session.taps.tryEmit("kept")
        compose.waitForIdle()
        compose.onNodeWithText("an old note").assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.color_blue)).assertIsSelected()

        compose.onNodeWithContentDescription(text(R.string.color_green)).performClick()
        compose.waitForIdle()

        assertEquals(HighlightColor.GREEN, highlights.kept(book.id).single().color)
        compose.onNodeWithContentDescription(text(R.string.color_green)).assertIsSelected()
        assertEquals(HighlightColor.GREEN, session.drawn.last().single().color)
    }

    @Test
    fun aTappedHighlightCanBeDeleted() {
        show(kept)

        session.taps.tryEmit("kept")
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.highlight_delete)).performClick()
        compose.waitForIdle()

        assertTrue(highlights.kept(book.id).isEmpty())
        assertTrue(session.drawn.last().isEmpty())
        compose.onNodeWithText(text(R.string.highlight_title)).assertDoesNotExist()
    }

    @Test
    fun theAnnotationListShowsEveryHighlightAndChoosingOneGoesThere() {
        show(kept, EpubHighlight("first", early, "the earliest words", HighlightColor.PINK, null, null, 2L))
        openAnnotationList()

        compose.onNodeWithText("12% · the earliest words").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.annotation_note, "an old note")).assertIsDisplayed()
        compose.onNodeWithText("80% · words marked before").performClick()
        compose.waitForIdle()

        assertEquals(listOf(late), session.returnedTo)
    }

    @Test
    fun aHighlightCanBeDeletedFromTheListAndAnEmptyListSaysSo() {
        show(kept)
        openAnnotationList()

        compose.onNodeWithContentDescription(text(R.string.annotation_delete)).performClick()
        compose.waitForIdle()

        assertTrue(highlights.kept(book.id).isEmpty())
        compose.onNodeWithText(text(R.string.annotations_empty)).assertIsDisplayed()
    }

    @Test
    fun theNotesMenuAsksForEachKindOfExportWithTheBooksHighlights() {
        show(kept)

        chooseFromNotesMenu(R.string.notes_export_file)
        chooseFromNotesMenu(R.string.notes_export_epub)
        chooseFromNotesMenu(R.string.notes_export_html)
        chooseFromNotesMenu(R.string.notes_export_markdown)

        val exports = asked.filterIsInstance<NotesRequest.Export>()
        assertEquals(
            listOf(
                NotesExport.ANNOTATION_FILE,
                NotesExport.EPUB_WITH_NOTES,
                NotesExport.WEB_PAGE,
                NotesExport.MARKDOWN,
            ),
            exports.map { it.kind },
        )
        assertEquals(listOf(kept), exports.first().shelf.highlights)
        assertEquals(book, exports.first().shelf.book)
        assertEquals("A Novel.epub", exports[1].fileName)
    }

    @Test
    fun theNotesMenuAsksToImportAnAnnotationFile() {
        show()

        chooseFromNotesMenu(R.string.notes_import)

        assertTrue(asked.single() is NotesRequest.Import)
        assertEquals(book, asked.single().shelf.book)
    }

    @Test
    fun theReaderIsToldHowAnExportOrImportWent() {
        val resources = context.resources

        assertEquals(text(R.string.export_done), NotesResult.Exported(true).message(resources))
        assertEquals(text(R.string.export_failed), NotesResult.Exported(false).message(resources))
        assertEquals(text(R.string.notes_import_unreadable), NotesResult.Imported(null).message(resources))
        assertEquals(text(R.string.notes_import_none), NotesResult.Imported(0).message(resources))
        assertEquals("1 annotation imported.", NotesResult.Imported(1).message(resources))
        assertEquals("3 annotations imported.", NotesResult.Imported(3).message(resources))
    }

    @Test
    fun aBookThatCannotBeOpenedHasNoNotesMenu() {
        runBlocking { library.add(book) }
        val storage = EpubStorage(library, InMemoryEpubLocations(), InMemoryTypography(), InMemoryBookmarks())
        val tools = EpubTools({ _, _ -> null }, EpubMarksViewModel(book.id, highlights)) { asked += it }
        val reader = EpubReaderViewModel(book.id, storage)
        compose.setContent { EpubReaderScreen(reader, tools, onClose = {}) }
        compose.waitForIdle()

        compose.onNodeWithTag(EpubTags.NOTES_MENU).assertDoesNotExist()
        assertNull(session.shownWith)
    }
}
