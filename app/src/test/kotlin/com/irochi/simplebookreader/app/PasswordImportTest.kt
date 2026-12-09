package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.library.LibraryActions
import com.irochi.simplebookreader.app.library.LibraryScreen
import com.irochi.simplebookreader.app.library.LibraryTags
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.app.library.PasswordAsked
import com.irochi.simplebookreader.app.library.ShelfActions
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookKey
import com.irochi.simplebookreader.domain.library.BookUnlocker
import com.irochi.simplebookreader.domain.library.StoredBookFile
import com.irochi.simplebookreader.domain.library.BookProbe
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportStorage
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ProbeResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Adding a PDF that opens only with a password: the reader is asked for it, again if it is wrong. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class PasswordImportTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val covers = NoCovers()
    private val files = InMemoryBookFiles()
    private val shelves = ImportStorage(library, files, covers, InMemoryFingerprints())
    private var made = 0
    private val tried = mutableListOf<String>()

    /** Files are protected until the right password has been used on them. */
    private var protected = true
    private val importBook = ImportBook(
        shelves,
        BookProbe { _, _ -> if (protected) ProbeResult.PasswordProtected else ProbeResult.Readable(PageCount(7)) },
        { BookId("imported-${++made}") },
        { 9L },
        setOf(BookFormat.PDF),
        unlocker = object : BookUnlocker {
            override suspend fun unlock(file: StoredBookFile, password: String): Boolean {
                slow?.await()
                tried += password
                return (password == PASSWORD).also { if (it) protected = false }
            }

            override suspend fun pagesWith(file: StoredBookFile, password: String): PageCount? {
                looked += password
                return PageCount(7).takeIf { password == PASSWORD }
            }
        },
    )
    private val looked = mutableListOf<String>()

    /** When set, taking the password off waits here, like a large file would. */
    private var slow: CompletableDeferred<Unit>? = null
    private val actions = LibraryActions(importBook, DeleteBook(shelves), InMemoryFolders(), InMemoryHistory())
    private val viewModel = LibraryViewModel(library, actions)
    private val secret = ImportCandidate("Contract.pdf", "content://secret")

    private fun pickTheProtectedFile() {
        compose.setContent { LibraryScreen(viewModel, covers, ShelfActions({}, {}, {})) }
        viewModel.import(secret)
        compose.waitForIdle()
    }

    private fun type(password: String, then: String = LibraryTags.PASSWORD_REMOVE) {
        compose.onNodeWithTag(LibraryTags.PASSWORD).performTextInput(password)
        compose.onNodeWithTag(then).performClick()
        compose.waitForIdle()
    }

    private fun titles() = runBlocking { library.books().first() }.map { it.title }

    private fun text(id: Int) = context.getString(id)

    @Test
    fun aProtectedFileAsksForItsPasswordAndWhetherToRemoveIt() {
        pickTheProtectedFile()

        compose.onNodeWithText(text(R.string.password_title)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.password_message, "Contract.pdf")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.password_wrong)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.password_question)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.password_note)).assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.PASSWORD_REMOVE).assertIsNotEnabled()
        compose.onNodeWithTag(LibraryTags.PASSWORD_KEEP).assertIsNotEnabled()
        assertEquals(emptyList<String>(), titles())
        assertNull("no notice besides the question", viewModel.notice.value)
    }

    @Test
    fun removingThePasswordAddsTheBookWithItsProtectionTakenOff() {
        pickTheProtectedFile()

        type(PASSWORD)

        compose.onNodeWithText(text(R.string.password_title)).assertDoesNotExist()
        assertEquals(listOf("Contract"), titles())
        assertEquals(listOf(PASSWORD), tried)
        assertEquals(emptyList<String>(), looked)
    }

    @Test
    fun keepingThePasswordAddsTheBookAndLeavesItsCopyProtected() {
        pickTheProtectedFile()

        type(PASSWORD, then = LibraryTags.PASSWORD_KEEP)

        compose.onNodeWithText(text(R.string.password_title)).assertDoesNotExist()
        assertEquals(listOf("Contract"), titles())
        assertEquals("the copy is not rewritten", emptyList<String>(), tried)
        assertEquals(listOf(PASSWORD), looked)
    }

    @Test
    fun aWrongPasswordIsRefusedWhenKeepingTheProtectionToo() {
        pickTheProtectedFile()

        type("a guess", then = LibraryTags.PASSWORD_KEEP)

        compose.onNodeWithText(text(R.string.password_wrong)).assertIsDisplayed()
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun aWrongPasswordSaysSoAndAsksAgainWithAnEmptyField() {
        pickTheProtectedFile()

        type("a guess")

        compose.onNodeWithText(text(R.string.password_wrong)).assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.PASSWORD_REMOVE).assertIsNotEnabled()
        assertEquals(emptyList<String>(), titles())

        type(PASSWORD)

        compose.onNodeWithTag(LibraryTags.PASSWORD_REMOVE).assertDoesNotExist()
        assertEquals(listOf("Contract"), titles())
        assertEquals(listOf("a guess", PASSWORD), tried)
    }

    @Test
    fun whileThePasswordIsBeingTriedTheQuestionSaysSoAndTakesNoSecondAnswer() {
        pickTheProtectedFile()
        val gate = CompletableDeferred<Unit>().also { slow = it }
        compose.onNodeWithTag(LibraryTags.PASSWORD_CHECKING).assertDoesNotExist()

        type(PASSWORD)

        compose.onNodeWithTag(LibraryTags.PASSWORD_CHECKING).assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.PASSWORD_REMOVE).assertIsNotEnabled()
        compose.onNodeWithTag(LibraryTags.PASSWORD_KEEP).assertIsNotEnabled()
        viewModel.unlockWith(BookKey(PASSWORD, removeProtection = true))

        gate.complete(Unit)
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.password_title)).assertDoesNotExist()
        assertEquals("tried once, although answered twice", listOf(PASSWORD), tried)
        assertEquals(listOf("Contract"), titles())
    }

    @Test
    fun cancellingAddsNothingAndALaterPasswordGoesNowhere() {
        pickTheProtectedFile()
        compose.onNodeWithTag(LibraryTags.PASSWORD).performTextInput("half typed")
        compose.onNodeWithTag(LibraryTags.PASSWORD_KEEP).assertIsEnabled()

        compose.onNodeWithTag(LibraryTags.PASSWORD_CANCEL).performClick()
        compose.waitForIdle()
        viewModel.unlockWith(BookKey(PASSWORD, removeProtection = true))
        compose.waitForIdle()

        compose.onNodeWithText(text(R.string.password_title)).assertDoesNotExist()
        assertEquals(emptyList<String>(), titles())
        assertEquals(emptyList<String>(), tried)
    }

    @Test
    fun aSecondCopyOfAProtectedBookKeepsTheNameChosenThroughThePasswordQuestion() {
        pickTheProtectedFile()
        type(PASSWORD)
        protected = true

        viewModel.import(secret)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.duplicate_title)).assertIsDisplayed()
        viewModel.addDuplicateAs("Contract for notes")
        compose.waitForIdle()

        assertEquals(PasswordAsked(secret, "Contract for notes", wrong = false), viewModel.password.value)
        type(PASSWORD)

        assertEquals(listOf("Contract", "Contract for notes"), titles().sorted())
        assertNull(viewModel.password.value)
    }

    private companion object {
        const val PASSWORD = "reader"
    }
}
