package com.simplebookreader.app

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
import com.simplebookreader.app.common.BookTags
import com.simplebookreader.app.epub.EpubTags
import com.simplebookreader.data.LibraryStorage
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.ImportCandidate
import com.simplebookreader.domain.library.ImportResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** EPUB from end to end with the real engine: import, open, turn pages, change the text, reopen. */
@RunWith(AndroidJUnit4::class)
class EpubAcceptanceTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as ReaderApplication
    private val storage = LibraryStorage.inMemory(context)
    private val container = AppContainer.withEngines(context, storage)

    @Before
    fun useThrowawayStorage() = app.replaceContainer(container)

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

    private companion object {
        const val TIMEOUT_MILLIS = 15_000L
    }
}
