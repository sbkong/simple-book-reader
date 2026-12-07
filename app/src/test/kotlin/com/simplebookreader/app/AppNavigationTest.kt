package com.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.simplebookreader.app.reader.ReaderTags
import com.simplebookreader.data.LibraryStorage
import com.simplebookreader.domain.library.Book
import com.simplebookreader.domain.library.BookFormat
import com.simplebookreader.domain.library.BookId
import com.simplebookreader.domain.library.BookProbe
import com.simplebookreader.domain.library.PageCount
import com.simplebookreader.domain.library.ProbeResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The two screens wired together as the app wires them, with the PDF engine replaced by fakes. */
@RunWith(RobolectricTestRunner::class)
class AppNavigationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val storage = LibraryStorage.inMemory(context)

    @Before
    fun useFakeEngine() {
        val container = AppContainer(storage, NoCovers(), BookProbe { _, _ -> ProbeResult.Corrupted }) { FakePages() }
        (context as ReaderApplication).replaceContainer(container)
        runBlocking { storage.library.add(Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(2), 1L)) }
    }

    @After
    fun tearDown() = storage.close()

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
            compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertTextEquals("1 / 2")

            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()
            compose.onNodeWithText(context.getString(R.string.library_title)).assertIsDisplayed()
        }
    }
}
