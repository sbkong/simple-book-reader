package com.irochi.simplebookreader.app

import android.net.Uri
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookKey
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportResult
import com.irochi.simplebookreader.engine.pdf.PdfBook
import com.irochi.simplebookreader.engine.pdf.PdfOpenResult
import com.irochi.simplebookreader.engine.pdf.PdfiumDocument
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import javax.inject.Inject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Acceptance scenario 8 (password PDF) and the warning before a signed PDF is annotated, end to end. */
@HiltAndroidTest
@UninstallModules(StorageModule::class)
@RunWith(AndroidJUnit4::class)
class ProtectedPdfAcceptanceTest {
    @get:Rule(order = 0)
    val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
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

    @Test
    fun aPasswordPdfIsAddedOnlyWithItsPasswordAndThenOpensAndTakesNotesLikeAnyBook() {
        val picked = fromAssets("password-protected.pdf")
        val original = picked.readBytes()

        assertEquals(ImportResult.PasswordProtected, import(picked, null))
        assertEquals(ImportResult.WrongPassword, import(picked, "a guess"))
        assertTrue("nothing is added by a refusal", books().isEmpty())

        val book = (import(picked, PASSWORD) as ImportResult.Imported).book
        val copy = container.storage.files.locate(book.id, book.format).path

        assertArrayEquals("the file the reader picked is not changed", original, picked.readBytes())
        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(picked.path))
        assertTrue("the library's copy opens without a password", openable(copy))
        assertTrue("the cover is made from the unlocked copy", File(container.covers.locate(book.id).path).length() > 0)

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary(book.title).assertIsDisplayed().performClick()
            val before = inFile(copy)
            compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
            drawALineAndFinish()
            compose.waitUntil(TIMEOUT_MILLIS) { inFile(copy) == before + 1 }
        }
        assertTrue("still an ordinary file after saving into it", openable(copy))
        assertEquals("the same file is recognised next time", book, (import(picked, null) as ImportResult.AlreadyInLibrary).existing)
    }

    @Test
    fun aPdfKeptProtectedAsksForItsPasswordEachTimeItIsOpenedAndSavesNotesWithoutLosingIt() {
        val picked = fromAssets("password-protected.pdf")
        assertEquals(ImportResult.WrongPassword, import(picked, "a guess", remove = false))

        val book = (import(picked, PASSWORD, remove = false) as ImportResult.Imported).book
        val copy = container.storage.files.locate(book.id, book.format).path

        assertEquals("the library's copy is still protected", PdfOpenResult.PasswordProtected, PdfiumDocument.open(copy))
        val padlock = File(container.covers.locate(book.id).path).readBytes()
        assertTrue("its cover is a padlock, not its first page", padlock.isNotEmpty())
        val before = inFile(copy, PASSWORD)

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary(book.title).performClick()
            waitFor(context.getString(R.string.locked_title)).assertIsDisplayed()
            compose.onNodeWithTag(AnnotateTags.TOGGLE).assertDoesNotExist()

            typePassword("a guess")
            waitFor(context.getString(R.string.password_wrong)).assertIsDisplayed()

            typePassword(PASSWORD)
            compose.waitUntil(TIMEOUT_MILLIS) {
                compose.onAllNodes(hasTestTag(AnnotateTags.TOGGLE)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
            drawALineAndFinish()
            compose.waitUntil(TIMEOUT_MILLIS) { inFile(copy, PASSWORD) == before + 1 }
            assertEquals(PASSWORD, container.keys.of(book.id))
        }
        assertEquals("saving notes does not take the password off", PdfOpenResult.PasswordProtected, PdfiumDocument.open(copy))
        assertEquals(book, (import(picked, null) as ImportResult.AlreadyInLibrary).existing)
    }

    @Test
    fun aPdfKeptProtectedCanHaveItsPasswordTakenOffForGoodWhenItIsOpened() {
        val picked = fromAssets("password-protected.pdf")
        val book = (import(picked, PASSWORD, remove = false) as ImportResult.Imported).book
        val copy = container.storage.files.locate(book.id, book.format).path
        val padlock = File(container.covers.locate(book.id).path).readBytes()

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary(book.title).performClick()
            waitFor(context.getString(R.string.locked_title))
            compose.onNodeWithTag(ReaderTags.PASSWORD_REMOVE).performClick()
            typePassword(PASSWORD)
            compose.waitUntil(TIMEOUT_MILLIS) {
                compose.onAllNodes(hasTestTag(AnnotateTags.TOGGLE)).fetchSemanticsNodes().isNotEmpty()
            }
        }

        assertTrue("the library's copy opens without a password from now on", openable(copy))
        assertNull("no password is kept for it", container.keys.of(book.id))
        val cover = File(container.covers.locate(book.id).path).readBytes()
        assertTrue("its own first page takes the padlock's place", !cover.contentEquals(padlock))
        assertEquals(PdfOpenResult.PasswordProtected, PdfiumDocument.open(picked.path))

        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(TIMEOUT_MILLIS) {
                compose.onAllNodes(hasTestTag(AnnotateTags.TOGGLE)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag(ReaderTags.PASSWORD).assertDoesNotExist()
        }
    }

    private fun typePassword(password: String) {
        compose.onNodeWithTag(ReaderTags.PASSWORD).performTextInput(password)
        // With the keyboard up on a wide screen the button may be below what is on screen.
        compose.onNodeWithTag(ReaderTags.PASSWORD_OPEN).performScrollTo().performClick()
    }

    @Test
    fun aSignedPdfWarnsBeforeAnnotatingAndNothingIsWrittenUnlessTheReaderAgrees() {
        val book = (import(fromAssets("signed.pdf"), null) as ImportResult.Imported).book
        val copy = container.storage.files.locate(book.id, book.format).path
        val untouched = File(copy).readBytes()

        ActivityScenario.launch(MainActivity::class.java).use {
            bookInLibrary(book.title).performClick()
            compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
            waitFor(context.getString(R.string.signed_title)).assertIsDisplayed()
            compose.onNodeWithTag(AnnotateTags.tool(Tool.PEN)).assertDoesNotExist()

            compose.onNodeWithTag(AnnotateTags.SIGNED_CANCEL).performClick()
            compose.onNodeWithTag(AnnotateTags.tool(Tool.PEN)).assertDoesNotExist()
            assertArrayEquals("declining leaves the file as it was", untouched, File(copy).readBytes())

            compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
            waitFor(context.getString(R.string.signed_title))
            compose.onNodeWithTag(AnnotateTags.SIGNED_CONTINUE).performClick()
            drawALineAndFinish()
            compose.waitUntil(TIMEOUT_MILLIS) { inFile(copy) == 1 }
        }
    }

    private fun drawALineAndFinish() {
        compose.waitUntil(TIMEOUT_MILLIS) {
            compose.onAllNodes(hasTestTag(AnnotateTags.tool(Tool.PEN))).fetchSemanticsNodes().isNotEmpty()
        }
        // The pen is in hand already; choosing it again would put it down.
        compose.onNodeWithTag(ReaderTags.pageImage(PageIndex(0))).performTouchInput {
            swipe(Offset(width * 0.2f, height * 0.4f), Offset(width * 0.8f, height * 0.4f))
        }
        compose.onNodeWithTag(AnnotateTags.DONE).performScrollTo().performClick()
    }

    private fun books(): List<Book> = runBlocking { storage.library.books().first() }

    private fun openable(path: String): Boolean =
        (PdfiumDocument.open(path) as? PdfOpenResult.Opened)?.document?.use { true } ?: false

    /** How many annotations are on the first page of the file right now. */
    private fun inFile(path: String, password: String? = null): Int =
        runBlocking { PdfBook(path, password = password).use { it.annotations.on(PageIndex(0)).size } }

    private fun waitFor(text: String): SemanticsNodeInteraction {
        compose.waitUntil(TIMEOUT_MILLIS) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNodeWithText(text)
    }

    private fun bookInLibrary(title: String): SemanticsNodeInteraction = waitFor(title)

    private fun import(file: File, password: String?, remove: Boolean = true): ImportResult = runBlocking {
        val key = password?.let { BookKey(it, removeProtection = remove) }
        container.importBook(ImportCandidate(file.name, Uri.fromFile(file).toString()), key = key)
    }

    private fun fromAssets(name: String): File {
        val file = File(context.cacheDir, name)
        instrumentation.context.assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
        return file
    }

    private companion object {
        const val PASSWORD = "reader"
        const val TIMEOUT_MILLIS = 5_000L
    }
}
