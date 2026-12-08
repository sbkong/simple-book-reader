package com.irochi.simplebookreader.app

import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.epub.NotesExport
import com.irochi.simplebookreader.app.epub.NotesRequest
import com.irochi.simplebookreader.app.epub.NotesResult
import com.irochi.simplebookreader.app.epub.NotesShelf
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.SetStamp
import com.irochi.simplebookreader.domain.annotation.SharedBook
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.annotation.SharedPassage
import com.irochi.simplebookreader.domain.annotation.decodeAnnotationSet
import com.irochi.simplebookreader.domain.annotation.encodeAnnotationSet
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** EPUB from end to end with the real engine: import, open, turn pages, change the text, reopen. */
@HiltAndroidTest
@UninstallModules(StorageModule::class)
@RunWith(AndroidJUnit4::class)
class EpubAcceptanceTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    /** The library is forgotten after each test; the engines are the real ones. */
    @BindValue
    @JvmField
    val storage: LibraryStorage = LibraryStorage.inMemory(context)

    @Inject
    lateinit var container: AppContainer

    @Before
    fun buildTheApp() = hilt.inject()

    @After
    fun tearDown() = storage.close()

    private fun import(file: File): ImportResult = runBlocking {
        container.importBook(ImportCandidate(file.name, Uri.fromFile(file).toString()))
    }

    private fun waitFor(what: String, condition: () -> Boolean) {
        try {
            compose.waitUntil(TIMEOUT_MILLIS, condition)
        } catch (late: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("Timed out waiting for $what", late)
        }
    }

    private fun progress(): String? =
        compose.onAllNodes(hasTestTag(EpubTags.PROGRESS)).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun openFromLibrary(title: String) {
        waitFor("$title in the library") { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(title).performClick()
        waitFor("the book to open") { progress() != null }
    }

    private fun turnForward() =
        compose.onNodeWithTag(EpubTags.PAGES).performTouchInput { click(Offset(width * 0.95f, height / 2f)) }

    @Test
    fun anImportedEpubShowsInTheLibraryAndReopensWhereReadingStopped() {
        val result = import(SampleEpub.withChapters(6, name = "A Sample Novel.epub"))
        val book = (result as? ImportResult.Imported)?.book ?: throw AssertionError("expected an import, got $result")
        assertEquals(BookFormat.EPUB, book.format)
        assertTrue("the cover is saved at import", File(container.covers.locate(book.id).path).length() > 0)

        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("A Sample Novel")
            assertEquals("0%", progress())

            repeat(3) { turnForward() }
            waitFor("progress to move from 0%") { progress() != "0%" }
            val left = progress()

            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
            openFromLibrary("A Sample Novel")
            assertEquals("reopens where reading stopped", left, progress())
        }
    }

    @Test
    fun choosingAChapterInTheContentsGoesThere() {
        import(SampleEpub.withChapters(6, name = "Chapters.epub"))

        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("Chapters")
            assertEquals("0%", progress())

            compose.onNodeWithTag(BookTags.CONTENTS).performClick()
            compose.onNodeWithText("Chapter 4").performClick()

            waitFor("progress to reach chapter 4") { (progress()?.removeSuffix("%")?.toIntOrNull() ?: 0) >= 40 }
        }
    }

    @Test
    fun searchingAnEpubListsMatchesAndGoesToTheChosenOne() {
        import(SampleEpub.withChapters(6, name = "Findable.epub"))

        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("Findable")
            compose.onNodeWithTag(BookTags.CONTENTS).performClick()
            compose.onNodeWithText(context.getString(R.string.book_search)).performClick()
            // Typed in capitals so the text in the field cannot be mistaken for the result below it.
            compose.onNodeWithTag(BookTags.SEARCH_FIELD).performTextInput("CHAPTER 5, PARAGRAPH 2")
            compose.onNodeWithContentDescription(context.getString(R.string.search_go)).performClick()

            waitFor("the match to be listed") {
                compose.onAllNodes(hasText("Chapter 5, paragraph 2", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Chapter 5, paragraph 2", substring = true).performClick()
            waitFor("progress to reach chapter 5") { (progress()?.removeSuffix("%")?.toIntOrNull() ?: 0) >= 60 }
        }
    }

    @Test
    fun theTextSettingIsSharedByEveryEpub() {
        import(SampleEpub.withChapters(2, name = "First.epub"))
        import(SampleEpub.withChapters(3, name = "Second.epub"))

        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("First")
            compose.onNodeWithTag(EpubTags.TEXT_OPTIONS).performClick()
            compose.onNodeWithText(context.getString(R.string.epub_text_larger)).performClick()
            waitFor("the larger text to be saved") {
                runBlocking { storage.typography.typography().first().fontSizePercent } == 110
            }
            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()

            openFromLibrary("Second")
            compose.onNodeWithTag(EpubTags.TEXT_OPTIONS).performClick()
            compose.onNodeWithText(context.getString(R.string.epub_text_larger)).performClick()
            waitFor("the second book to start from the shared size") {
                runBlocking { storage.typography.typography().first().fontSizePercent } == 120
            }
        }
    }

    @Test
    fun aFileThatIsNotAnEpubIsRefused() {
        assertEquals(ImportResult.Corrupted, import(SampleEpub.garbage()))
    }

    private fun carriedOut(request: NotesRequest, file: File): NotesResult {
        val results = java.util.concurrent.LinkedBlockingQueue<NotesResult>()
        container.epubNotes.answered(request, Uri.fromFile(file).toString()) { results.put(it) }
        return results.poll(TIMEOUT_MILLIS, java.util.concurrent.TimeUnit.MILLISECONDS)
            ?: throw AssertionError("the request never finished")
    }

    @Test
    fun highlightsFromAnotherReaderAreImportedListedAndGoBackOutInEveryForm() {
        val result = import(SampleEpub.withChapters(6, name = "Shared Notes.epub"))
        val book = (result as? ImportResult.Imported)?.book ?: throw AssertionError("expected an import, got $result")
        val theirs = SharedHighlight(
            "from-thorium",
            SharedPassage("OEBPS/chapter3.xhtml", "quick brown fox", "The ", " jumps", 0.5f),
            HighlightColor.GREEN,
            "noted on a PC",
            null,
            7L,
        )
        val picked = File(context.cacheDir, "theirs.annotation")
        picked.writeText(encodeAnnotationSet(SharedBook("Shared Notes", null), listOf(theirs), SetStamp("s", 0)))
        val session = runBlocking { checkNotNull(container.openEpub(book, null)) }

        val imported = carriedOut(NotesRequest.Import(NotesShelf(book, emptyList(), session.sharing)), picked)

        assertEquals(NotesResult.Imported(1), imported)
        val kept = runBlocking { storage.epubHighlights.of(book.id).first() }
        assertEquals("Chapter 3", kept.single().chapter)

        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("Shared Notes")
            compose.onNodeWithTag(BookTags.CONTENTS).performClick()
            compose.onNodeWithText(context.getString(R.string.book_annotations)).performClick()
            waitFor("the imported highlight in the list") {
                compose.onAllNodes(hasText("42% · quick brown fox")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("42% · quick brown fox").performClick()
            waitFor("the pages to go to the highlight") { (progress()?.removeSuffix("%")?.toIntOrNull() ?: 0) >= 33 }
        }

        val shelf = NotesShelf(book, kept, session.sharing)
        val annotationFile = File(context.cacheDir, "out.annotation")
        assertEquals(NotesResult.Exported(true), carriedOut(NotesRequest.Export(NotesExport.ANNOTATION_FILE, shelf), annotationFile))
        val written = checkNotNull(decodeAnnotationSet(annotationFile.readText())).single()
        assertEquals(theirs.passage, written.passage)
        assertEquals("noted on a PC", written.note)

        val copy = File(context.cacheDir, "Shared Notes with notes.epub")
        assertEquals(NotesResult.Exported(true), carriedOut(NotesRequest.Export(NotesExport.EPUB_WITH_NOTES, shelf), copy))
        java.util.zip.ZipFile(copy).use { zip ->
            val inside = zip.getInputStream(zip.getEntry("META-INF/annotations.annotation")).readBytes().toString(Charsets.UTF_8)
            assertEquals(listOf("from-thorium"), decodeAnnotationSet(inside)?.map { it.id })
        }
        assertTrue("the copy is still a book that can be added", import(copy) is ImportResult.Imported)

        val page = File(context.cacheDir, "notes.html")
        assertEquals(NotesResult.Exported(true), carriedOut(NotesRequest.Export(NotesExport.WEB_PAGE, shelf), page))
        assertTrue(page.readText().contains("<blockquote>quick brown fox</blockquote>"))
        session.close()
    }

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
    }
}
