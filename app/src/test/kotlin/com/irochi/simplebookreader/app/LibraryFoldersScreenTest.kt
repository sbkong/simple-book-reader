package com.irochi.simplebookreader.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.library.LibraryActions
import com.irochi.simplebookreader.app.library.LibraryScreen
import com.irochi.simplebookreader.app.library.LibraryTags
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.app.library.ShelfActions
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookProbe
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.Folder
import com.irochi.simplebookreader.domain.library.FolderId
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportStorage
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.library.ProbeResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Folders in the library, on a screen held upright: the shelves are a row above the books. */
@Config(qualifiers = "w800dp-h1200dp")
@RunWith(RobolectricTestRunner::class)
class LibraryFoldersScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val library = InMemoryLibrary()
    private val folders = InMemoryFolders()
    private val covers = NoCovers()
    private val first = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(3), 3L)
    private val second = Book(BookId("b2"), "A Novel", BookFormat.PDF, PageCount(9), 2L)
    private val third = Book(BookId("b3"), "Third Book", BookFormat.PDF, PageCount(5), 1L)
    private val study = Folder(FolderId("f1"), "Study", 1L)
    private val opened = mutableListOf<Book>()

    private fun show(vararg existing: Folder) {
        runBlocking {
            listOf(first, second, third).forEach { library.add(it) }
            existing.forEach { folders.save(it) }
        }
        val shelves = ImportStorage(library, InMemoryBookFiles(), covers, InMemoryFingerprints())
        val noProbe = BookProbe { _, _ -> ProbeResult.Corrupted }
        val importBook = ImportBook(shelves, noProbe, { BookId("x") }, { 1L }, setOf(BookFormat.PDF))
        val actions = LibraryActions(importBook, DeleteBook(shelves), folders, InMemoryHistory())
        val viewModel = LibraryViewModel(library, actions)
        compose.setContent { LibraryScreen(viewModel, covers, ShelfActions({}, { opened += it })) }
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag).performClick()
        compose.waitForIdle()
    }

    private fun longPress(title: String) {
        compose.onNodeWithText(title).performTouchInput { longClick() }
        compose.waitForIdle()
    }

    private fun typeFolderName(name: String) {
        compose.onNodeWithTag(LibraryTags.FOLDER_NAME).performTextInput(name)
        compose.onNodeWithText(text(R.string.folder_save)).performClick()
        compose.waitForIdle()
    }

    private fun places() = folders.kept.value.places

    @Test
    fun allBooksAreShownAtFirstAndANewFolderAppearsAmongTheShelves() {
        show()
        compose.onNodeWithTag(LibraryTags.ALL_BOOKS).assertIsSelected()
        compose.onNodeWithText("All books (3)").assertIsDisplayed()

        tap(LibraryTags.NEW_FOLDER)
        typeFolderName("Study")

        compose.onNodeWithText("Study (0)").assertIsDisplayed()
        assertEquals(listOf("Study"), folders.kept.value.folders.map { it.name })
    }

    @Test
    fun theChipThatMakesAFolderComesRightAfterAllBooksAndBeforeTheFolders() {
        show(study)

        // Chips run across on a narrow screen and down on a wide one; either way they are in reading order.
        fun place(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.let { it.top + it.left }
        val all = place(LibraryTags.ALL_BOOKS)
        val new = place(LibraryTags.NEW_FOLDER)
        val folder = place(LibraryTags.folder(study.id))

        assertTrue("all books $all, new folder $new, the folder $folder", all < new && new < folder)
    }

    @Test
    fun aFolderNameThatCannotBeUsedIsRefusedWithAReason() {
        show(study)
        tap(LibraryTags.NEW_FOLDER)

        typeFolderName("study")

        compose.onNodeWithText(text(R.string.folder_name_taken)).assertIsDisplayed()
        assertEquals(1, folders.kept.value.folders.size)
    }

    @Test
    fun tickAllTicksEveryBookOnTheShelf() {
        show()
        longPress("Deep Learning")
        compose.onNodeWithText("1 selected").assertIsDisplayed()

        tap(LibraryTags.PICK_ALL)

        compose.onNodeWithText("3 selected").assertIsDisplayed()
    }

    @Test
    fun tickedBooksAreMovedToAFolderAndPickingEnds() {
        show(study)
        longPress("Deep Learning")
        compose.onNodeWithText("A Novel").performClick()

        tap(LibraryTags.MOVE_PICKED)
        compose.onNodeWithText(text(R.string.move_title)).assertIsDisplayed()
        tap(LibraryTags.moveTo(study.id))

        assertEquals(mapOf(first.id to study.id, second.id to study.id), places())
        compose.onNodeWithText("Study (2)").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.library_title)).assertIsDisplayed()
    }

    @Test
    fun lookingIntoAFolderShowsOnlyItsBooksAndItsNameAtTheTop() {
        show(study)
        runBlocking { folders.move(setOf(second.id), study.id) }
        compose.waitForIdle()

        tap(LibraryTags.folder(study.id))

        compose.onNodeWithTag(LibraryTags.folder(study.id)).assertIsSelected()
        compose.onNodeWithText("A Novel").assertIsDisplayed()
        compose.onNodeWithText("Deep Learning").assertDoesNotExist()
        compose.onNodeWithTag(LibraryTags.RENAME_FOLDER).assertIsDisplayed()

        compose.onNodeWithText("A Novel").performClick()
        assertEquals(listOf(second), opened)
    }

    @Test
    fun tickAllInsideAFolderTicksOnlyThatFoldersBooksAndTheyCanBeTakenOut() {
        show(study)
        runBlocking { folders.move(setOf(first.id, second.id), study.id) }
        compose.waitForIdle()
        tap(LibraryTags.folder(study.id))
        longPress("A Novel")

        tap(LibraryTags.PICK_ALL)
        compose.onNodeWithText("2 selected").assertIsDisplayed()

        tap(LibraryTags.MOVE_PICKED)
        tap(LibraryTags.MOVE_OUT)

        assertTrue(places().isEmpty())
        compose.onNodeWithText(text(R.string.folder_empty)).assertIsDisplayed()
    }

    @Test
    fun tickedBooksCanGoStraightIntoANewFolder() {
        show()
        longPress("Third Book")

        tap(LibraryTags.MOVE_PICKED)
        tap(LibraryTags.MOVE_TO_NEW)
        typeFolderName("To read")

        val made = folders.kept.value.folders.single()
        assertEquals("To read", made.name)
        assertEquals(mapOf(third.id to made.id), places())
        compose.onNodeWithText("To read (1)").assertIsDisplayed()
        compose.onNodeWithTag(LibraryTags.MOVE_PICKED).assertDoesNotExist()
    }

    @Test
    fun aFolderIsRenamedFromItsOwnBar() {
        show(study)
        tap(LibraryTags.folder(study.id))

        tap(LibraryTags.RENAME_FOLDER)
        compose.onNodeWithTag(LibraryTags.FOLDER_NAME).assertTextContains("Study")
        compose.onNodeWithTag(LibraryTags.FOLDER_NAME).performTextClearance()
        typeFolderName("Work")

        assertEquals("Work", folders.kept.value.folders.single().name)
        compose.onNodeWithText("Work (0)").assertIsDisplayed()
    }

    @Test
    fun removingAFolderAsksFirstKeepsItsBooksAndGoesBackToAllBooks() {
        show(study)
        runBlocking { folders.move(setOf(first.id), study.id) }
        compose.waitForIdle()
        tap(LibraryTags.folder(study.id))

        tap(LibraryTags.REMOVE_FOLDER)
        compose.onNodeWithText(text(R.string.folder_remove_message)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.folder_remove_confirm)).performClick()
        compose.waitForIdle()

        assertTrue(folders.kept.value.folders.isEmpty())
        compose.onNodeWithText("All books (3)").assertIsDisplayed()
        compose.onNodeWithText("Deep Learning").assertIsDisplayed()
    }

    @Test
    fun aFolderMadeWhileLookingIntoAnotherAppearsInsideItAndBooksCanBeMovedThere() {
        show(study)
        tap(LibraryTags.folder(study.id))

        tap(LibraryTags.NEW_FOLDER)
        typeFolderName("Maths")

        val maths = folders.kept.value.folders.first { it.name == "Maths" }
        assertEquals(study.id, maths.parent)
        compose.onNodeWithText("Study › Maths (0)").assertIsDisplayed()

        tap(LibraryTags.ALL_BOOKS)
        longPress("Third Book")
        tap(LibraryTags.MOVE_PICKED)
        compose.onNodeWithTag(LibraryTags.moveTo(maths.id)).assertTextEquals("Study › Maths")
        tap(LibraryTags.moveTo(maths.id))

        assertEquals(mapOf(third.id to maths.id), places())
        compose.onNodeWithText("Study › Maths (1)").assertIsDisplayed()
        compose.onNodeWithText("Study (0)").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun onATabletHeldSidewaysAFolderInsideAnotherIsSteppedInUnderIt() {
        val maths = Folder(FolderId("f2"), "Maths", 2L, parent = study.id)
        show(study, maths)

        compose.onNodeWithText("Maths (0)").assertIsDisplayed()
        assertTrue(boundsOf(LibraryTags.folder(maths.id)).left > boundsOf(LibraryTags.folder(study.id)).left)
        assertTrue(boundsOf(LibraryTags.folder(maths.id)).top >= boundsOf(LibraryTags.folder(study.id)).bottom - 1f)
    }

    private val novels = Folder(FolderId("f7"), "Novels", 7L)

    @Test
    fun aFolderIsMovedIntoAnotherFromItsOwnBarAndBackToTheTop() {
        show(study, novels)
        tap(LibraryTags.folder(novels.id))

        tap(LibraryTags.MOVE_FOLDER)
        compose.onNodeWithTag(LibraryTags.moveTo(novels.id)).assertDoesNotExist()
        tap(LibraryTags.moveTo(study.id))

        assertEquals(study.id, folders.kept.value.folders.first { it.id == novels.id }.parent)
        compose.onNodeWithText("Study › Novels (0)").assertIsDisplayed()

        tap(LibraryTags.MOVE_FOLDER)
        tap(LibraryTags.MOVE_OUT)
        assertEquals(null, folders.kept.value.folders.first { it.id == novels.id }.parent)
    }

    @Test
    fun aFolderCannotBeMovedWhereItsNameIsTakenAndTheDialogSaysSo() {
        val innerNovels = Folder(FolderId("f8"), "novels", 8L, parent = study.id)
        show(study, novels, innerNovels)
        tap(LibraryTags.folder(novels.id))

        tap(LibraryTags.MOVE_FOLDER)
        tap(LibraryTags.moveTo(study.id))

        compose.onNodeWithText(text(R.string.folder_move_name_taken)).assertIsDisplayed()
        assertEquals(null, folders.kept.value.folders.first { it.id == novels.id }.parent)
    }

    private fun boundsOf(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    @Test
    fun onAnUprightScreenTheShelvesAreARowAboveTheBooks() {
        show(study)

        val all = boundsOf(LibraryTags.ALL_BOOKS)
        val folder = boundsOf(LibraryTags.folder(study.id))
        val book = compose.onNodeWithText("Deep Learning").fetchSemanticsNode().boundsInRoot

        assertTrue("the shelves are side by side", folder.left > all.right - 1f && folder.top < all.bottom)
        assertTrue("and above the books", all.bottom <= book.top)
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp")
    fun onATabletHeldSidewaysTheShelvesAreAColumnBesideTheBooks() {
        show(study)

        val all = boundsOf(LibraryTags.ALL_BOOKS)
        val folder = boundsOf(LibraryTags.folder(study.id))
        val book = compose.onNodeWithText("Deep Learning").fetchSemanticsNode().boundsInRoot

        assertTrue("the shelves are one under another", folder.top >= all.bottom - 1f)
        assertTrue("and left of the books", all.right <= book.left)
    }

    @Test
    fun backingOutOfMovingKeepsTheBooksTickedAndWhereTheyWere() {
        show(study)
        longPress("Deep Learning")

        tap(LibraryTags.MOVE_PICKED)
        compose.onNodeWithText(text(R.string.duplicate_cancel)).performClick()
        compose.waitForIdle()

        assertTrue(places().isEmpty())
        compose.onNodeWithText("1 selected").assertIsDisplayed()
    }
}
