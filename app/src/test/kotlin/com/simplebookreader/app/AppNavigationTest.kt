package com.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.simplebookreader.app.epub.EpubTags
import com.simplebookreader.app.reader.ReaderTags
import com.simplebookreader.data.LibraryStorage
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.PageCount
import com.simplebookreader.domain.library.ProbeByFormat
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The two screens wired together as the app wires them, with the PDF engine replaced by fakes. */
// A tablet-sized screen, so both books fit in the library grid without scrolling.
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class AppNavigationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val storage = LibraryStorage.inMemory(context)
    private val epub = FakeEpubSession()

    @Before
    fun useFakeEngine() {
        val noEngines = ProbeByFormat(emptyMap())
        val container = AppContainer(storage, NoCovers(), noEngines, { FakePages() }, { _, _ -> epub })
        (context as ReaderApplication).replaceContainer(container)
        runBlocking {
            storage.library.add(Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(2), 1L))
            storage.library.add(Book(BookId("e1"), "A Novel", BookFormat.EPUB, PageCount(80), 2L))
        }
    }

    @After
    fun tearDown() = storage.close()

    @Test
    fun anEpubOpensInTheEpubReaderAndAPdfInThePageReader() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(TIMEOUT_MILLIS) {
                compose.onAllNodes(hasText("A Novel")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("A Novel").performClick()
            awaitTag(EpubTags.PROGRESS).assertTextEquals("0%")
            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()

            compose.waitUntil(TIMEOUT_MILLIS) {
                compose.onAllNodes(hasText("Deep Learning")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Deep Learning").performClick()
            awaitTag(ReaderTags.PAGE_INDICATOR).assertTextEquals("1 / 2")
        }
    }

    /** Screens load their book from storage after they appear, so wait for the part to show up. */
    private fun awaitTag(tag: String): SemanticsNodeInteraction {
        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithTag(tag)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
    }

    @Test
    fun tappingABookOpensItAndGoingBackReturnsToTheLibrary() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText(context.getString(R.string.library_title)).assertIsDisplayed()
            compose.waitUntil(TIMEOUT_MILLIS) {
                compose.onAllNodes(hasText("Deep Learning")).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("Deep Learning").performClick()
            awaitTag(ReaderTags.PAGE_INDICATOR).assertTextEquals("1 / 2")

            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
            compose.onNodeWithText(context.getString(R.string.library_title)).assertIsDisplayed()
        }
    }
}
