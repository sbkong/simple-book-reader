package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.epub.EpubTags
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookCovers
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.OpenTab
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ProbeByFormat
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The two screens wired together as the app wires them. Hilt builds the app's objects; the storage
 * is forgotten afterwards and the engines are fakes, since the PDF engine only runs on a device.
 */
// A tablet-sized screen, so both books fit in the library grid without scrolling.
@HiltAndroidTest
@UninstallModules(StorageModule::class, EnginesModule::class)
@Config(qualifiers = "w800dp-h1200dp", application = HiltTestApplication::class)
@RunWith(RobolectricTestRunner::class)
class AppNavigationTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val epub = FakeEpubSession()

    /** The pages of every paged book opened, in the order they were opened. */
    private val opened = mutableListOf<FakePages>()

    @BindValue
    @JvmField
    val storage: LibraryStorage = LibraryStorage.inMemory(context)

    @BindValue
    @JvmField
    val covers: BookCovers = NoCovers()

    @BindValue
    @JvmField
    val checks: BookChecks = BookChecks(ProbeByFormat(emptyMap()))

    @BindValue
    @JvmField
    val engines: Engines = Engines({ FakePages().also { opened += it } }, { _, _ -> epub })

    @Before
    fun addTwoBooks() {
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

    private fun openFromLibrary(title: String) {
        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(hasText(title)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(title).performClick()
    }

    private fun description(id: Int, title: String) = context.getString(id, title)

    @Test
    fun booksStayOpenAsTabsAndTheReaderSwitchesBetweenThemAndTheLibrary() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitLibrary()
            compose.onNodeWithTag(BookTags.TAB_STRIP).assertDoesNotExist()

            openFromLibrary("A Novel")
            awaitTag(EpubTags.PROGRESS)
            compose.onNodeWithContentDescription(description(R.string.tab_book, "A Novel")).assertIsSelected()

            compose.onNodeWithTag(BookTags.TAB_LIBRARY).performClick()
            compose.onNodeWithTag(BookTags.TAB_LIBRARY).assertIsSelected()
            openFromLibrary("Deep Learning")
            awaitTag(ReaderTags.PAGE_INDICATOR).assertTextEquals("1 / 2")
            compose.onNodeWithContentDescription(description(R.string.tab_book, "Deep Learning")).assertIsSelected()

            compose.onNodeWithContentDescription(description(R.string.tab_book, "A Novel")).performClick()
            awaitTag(EpubTags.PROGRESS).assertTextEquals("0%")
            compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR).assertDoesNotExist()
        }
    }

    @Test
    fun closingTheTabOnScreenShowsTheNextOpenBookAndClosingTheLastShowsTheLibrary() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("A Novel")
            awaitTag(EpubTags.PROGRESS)
            compose.onNodeWithTag(BookTags.TAB_LIBRARY).performClick()
            openFromLibrary("Deep Learning")
            awaitTag(ReaderTags.PAGE_INDICATOR)

            compose.onNodeWithContentDescription(description(R.string.tab_close, "Deep Learning")).performClick()
            awaitTag(EpubTags.PROGRESS)
            compose.onNodeWithTag(BookTags.TAB + "b1").assertDoesNotExist()

            compose.onNodeWithContentDescription(description(R.string.tab_close, "A Novel")).performClick()
            compose.onNodeWithText(context.getString(R.string.library_title)).assertIsDisplayed()
            compose.onNodeWithTag(BookTags.TAB_STRIP).assertDoesNotExist()
        }
    }

    @Test
    fun goingBackFromABookKeepsItsTabAndOpeningItAgainDoesNotAddAnother() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("Deep Learning")
            awaitTag(ReaderTags.PAGE_INDICATOR)
            compose.onNodeWithContentDescription(context.getString(R.string.reader_back)).performClick()

            compose.onNodeWithText(context.getString(R.string.library_title)).assertIsDisplayed()
            compose.onNodeWithTag(BookTags.TAB + "b1").assertIsDisplayed()
            openFromLibrary("Deep Learning")
            awaitTag(ReaderTags.PAGE_INDICATOR)

            compose.onAllNodes(hasTestTag(BookTags.TAB + "b1")).assertCountEquals(1)
        }
    }

    @Test
    fun startedAgainTheAppIsAtTheLibraryWithTheBooksOpenAndGoesOnWithTheOneThatWasReadWhenToldTo() {
        readBothBooksAndLeaveTheNovelOnScreen()

        ActivityScenario.launch(MainActivity::class.java).use {
            awaitLibrary().assertIsDisplayed()
            awaitTag(BookTags.CONTINUE_ASKED)
            compose.onNodeWithText(context.getString(R.string.continue_title)).assertIsDisplayed()
            compose.onNodeWithTag(EpubTags.PROGRESS).assertDoesNotExist()
            compose.onNodeWithTag(BookTags.TAB + "b1").assertExists()
            compose.onNodeWithTag(BookTags.TAB + "e1").assertExists()

            compose.onNodeWithText(context.getString(R.string.continue_yes)).performClick()

            awaitTag(EpubTags.PROGRESS)
            compose.onNodeWithTag(BookTags.CONTINUE_ASKED).assertDoesNotExist()
            compose.onNodeWithTag(BookTags.TAB + "b1").assertIsDisplayed()
            compose.onNodeWithTag(BookTags.TAB + "e1").assertIsSelected()
        }
    }

    @Test
    fun aBookNotGoneOnWithKeepsItsTabAndIsNotOfferedTheNextTimeAndOneNotAnsweredIsOfferedAgain() {
        readBothBooksAndLeaveTheNovelOnScreen()

        // The app is closed before the question is answered: it is asked again.
        ActivityScenario.launch(MainActivity::class.java).use { awaitTag(BookTags.CONTINUE_ASKED) }

        ActivityScenario.launch(MainActivity::class.java).use {
            awaitTag(BookTags.CONTINUE_ASKED)
            compose.onNodeWithText(context.getString(R.string.continue_no)).performClick()
            compose.waitForIdle()

            compose.onNodeWithTag(BookTags.CONTINUE_ASKED).assertDoesNotExist()
            awaitLibrary().assertIsDisplayed()
            compose.onNodeWithTag(BookTags.TAB + "e1").assertExists()
            compose.waitUntil(TIMEOUT_MILLIS) { runBlocking { storage.tabs.remembered() }.current == null }
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            awaitLibrary().assertIsDisplayed()
            awaitTag(BookTags.TAB + "e1")
            compose.onNodeWithTag(BookTags.CONTINUE_ASKED).assertDoesNotExist()
        }
    }

    /** Opens the two books one after the other and leaves the app with the second, a novel, on screen. */
    private fun readBothBooksAndLeaveTheNovelOnScreen() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("Deep Learning")
            awaitTag(ReaderTags.PAGE_INDICATOR)
            compose.onNodeWithContentDescription(context.getString(R.string.tab_library)).performClick()
            openFromLibrary("A Novel")
            awaitTag(EpubTags.PROGRESS)
            compose.waitUntil(TIMEOUT_MILLIS) { runBlocking { storage.tabs.remembered() }.current == BookId("e1") }
        }
    }

    @Test
    fun aBookClosedOrDeletedMeanwhileDoesNotComeBack() {
        ActivityScenario.launch(MainActivity::class.java).use {
            openFromLibrary("Deep Learning")
            awaitTag(ReaderTags.PAGE_INDICATOR)
            compose.onNodeWithContentDescription(context.getString(R.string.tab_library)).performClick()
            openFromLibrary("A Novel")
            awaitTag(EpubTags.PROGRESS)
            compose.onNodeWithContentDescription(description(R.string.tab_close, "A Novel")).performClick()
            awaitTag(ReaderTags.PAGE_INDICATOR)
        }
        runBlocking { storage.library.remove(BookId("b1")) }

        ActivityScenario.launch(MainActivity::class.java).use {
            awaitLibrary()
            compose.onNodeWithTag(BookTags.TAB_STRIP).assertDoesNotExist()
        }
    }

    @Test
    fun theLayoutChosenWhereNoBookIsReadIsForBooksWithNoneOfTheirOwnAndABookIsOpenedSo() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitLibrary()
            compose.openSettings()
            compose.onNodeWithText(context.getString(R.string.settings_title_default)).assertExists()
            compose.onNodeWithTag(BookTags.settingsTab("view")).performScrollTo().performClick()
            compose.onNodeWithText(context.getString(R.string.view_for_default)).assertExists()
            compose.onNodeWithText(context.getString(R.string.view_crop_margins)).performScrollTo().performClick()
            compose.waitUntil(TIMEOUT_MILLIS) {
                runBlocking { storage.layoutDefault.layout().first() }?.cropMargins == true
            }
            compose.onNodeWithTag(BookTags.SETTINGS_CLOSE).performClick()
            compose.waitForIdle()

            openFromLibrary("Deep Learning")
            awaitTag(ReaderTags.PAGE_INDICATOR).assertTextEquals("1 / 2")
            compose.waitUntil(TIMEOUT_MILLIS) { opened.lastOrNull()?.lastCropped == true }

            // Opened from the book, the settings begin with what is the book's own. What holds for
            // all books is the other side of them: changed there, the open book, which has no
            // layout of its own yet, follows at once and still has none.
            compose.openSettings()
            compose.onNodeWithTag(BookTags.SETTINGS_BOOK).assertExists()
            compose.onNodeWithText(context.getString(R.string.view_for_book)).assertExists()
            compose.onNodeWithTag(BookTags.settingsScope("all")).performClick()
            compose.onNodeWithTag(BookTags.settingsTab("view")).performScrollTo().performClick()
            compose.onNodeWithText(context.getString(R.string.view_for_default)).assertExists()
            compose.onNodeWithText(context.getString(R.string.view_crop_margins)).performScrollTo().performClick()
            compose.waitUntil(TIMEOUT_MILLIS) {
                runBlocking { storage.layoutDefault.layout().first() }?.cropMargins == false
            }
            compose.waitUntil(TIMEOUT_MILLIS) { opened.last().lastCropped == false }
            assertNull("following is not having one", runBlocking { storage.readingLayouts.layoutOf(BookId("b1")) })

            // What is chosen under the book's name is the book's alone.
            compose.onNodeWithTag(BookTags.settingsScope("book")).performClick()
            compose.onNodeWithTag(BookTags.SETTINGS_RESET).assertIsNotEnabled()
            compose.onNodeWithText(context.getString(R.string.view_crop_margins)).performScrollTo().performClick()
            compose.waitUntil(TIMEOUT_MILLIS) {
                runBlocking { storage.readingLayouts.layoutOf(BookId("b1")) }?.cropMargins == true
            }
            val forAll = runBlocking { storage.layoutDefault.layout().first() }
            assertEquals("the layout for all books is as it was", false, forAll?.cropMargins)
            compose.onNodeWithTag(BookTags.SETTINGS_RESET).assertIsEnabled()
        }
    }

    private fun chooseTheme(label: Int) {
        compose.openSettings()
        compose.onNodeWithText(context.getString(label)).performClick()
        // The settings are a screen of their own: the reader goes back from it to what was open.
        compose.onNodeWithTag(BookTags.SETTINGS_CLOSE).performClick()
        compose.waitForIdle()
    }

    @Test
    fun theLookChosenInTheLibraryIsKeptAndReachesTheBooks() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitLibrary()
            chooseTheme(R.string.theme_dark)
            compose.waitUntil(TIMEOUT_MILLIS) { runBlocking { storage.theme.theme().first() } == ReaderTheme.DARK }

            openFromLibrary("A Novel")
            awaitTag(EpubTags.PROGRESS)
            assertEquals(Paper.DARK, epub.paper)

            chooseTheme(R.string.theme_sepia)
            compose.waitUntil(TIMEOUT_MILLIS) { epub.paper == Paper.SEPIA }
            assertEquals(ReaderTheme.SEPIA, runBlocking { storage.theme.theme().first() })
        }
    }

    /** The app first reads which books were open last time, so the library appears a moment after it starts. */
    private fun awaitLibrary(): SemanticsNodeInteraction {
        val title = hasText(context.getString(R.string.library_title))
        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(title).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(context.getString(R.string.library_title))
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
            awaitLibrary().assertIsDisplayed()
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
