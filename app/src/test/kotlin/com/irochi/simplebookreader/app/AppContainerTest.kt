package com.irochi.simplebookreader.app

import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.irochi.simplebookreader.app.epub.EpubMarksViewModel
import com.irochi.simplebookreader.app.epub.EpubReaderViewModel
import com.irochi.simplebookreader.app.library.LibraryViewModel
import com.irochi.simplebookreader.app.reader.ReaderViewModel
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportResult
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import dagger.hilt.android.lifecycle.withCreationCallback
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The real wiring, built by Hilt exactly as in the installed app, as far as it can run on a PC:
 * the PDF engine itself only runs on a device.
 */
@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
    private fun <T : Any> inTheApp(work: (MainActivity) -> T): T {
        lateinit var result: T
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { result = work(it) }
        }
        return result
    }

    @Test
    fun bothKindsOfBookAreAcceptedForImport() {
        val gone = "file:///does/not/exist"

        val results = inTheApp { activity ->
            runBlocking {
                listOf("a.pdf", "a.epub", "a.mobi").map { activity.container.importBook(ImportCandidate(it, gone)) }
            }
        }

        assertEquals(listOf(ImportResult.Unreadable, ImportResult.Unreadable, ImportResult.Unsupported), results)
    }

    @Test
    fun anEpubWhoseFileIsMissingCannotBeOpened() {
        val lost = Book(BookId("lost"), "Lost", BookFormat.EPUB, PageCount(1), addedAt = 1L)

        val opened = inTheApp { activity -> listOf(runBlocking { activity.container.openEpub(lost, null) }) }

        assertNull(opened.single())
    }

    @Test
    fun anEpubHasNoPagesToChangeAndNothingToTakeBack() {
        val novel = Book(BookId("novel"), "Novel", BookFormat.EPUB, PageCount(1), addedAt = 1L)

        val answers = inTheApp { activity ->
            val changes = activity.container.pageChanges
            runBlocking {
                val made = changes.make(novel, PageEdit.Rotate(PageIndex(0), clockwise = true))
                listOf(made, changes.takeBack(novel), changes.canTakeBack(novel))
            }
        }

        assertEquals(listOf(null, null, false), answers)
    }

    @Test
    fun theAppsObjectsAreBuiltOnceAndSharedByEveryScreen() {
        val first = inTheApp { it.container }
        val second = inTheApp { it.container }

        assertSame(first, second)
        assertSame("books are imported into the storage the screens read", first.storage, second.storage)
    }

    @Test
    fun everyScreensViewModelCanBeBuiltForABook() {
        val built = inTheApp { activity ->
            val extras = activity.defaultViewModelCreationExtras
            val factory = activity.defaultViewModelProviderFactory
            val store = activity.viewModelStore
            val forPages = extras.withCreationCallback<ReaderViewModel.Factory> {
                it.create("b1", ReadingLayout.DEFAULT)
            }
            val forEpub = extras.withCreationCallback<EpubReaderViewModel.Factory> { it.create("e1") }
            val forMarks = extras.withCreationCallback<EpubMarksViewModel.Factory> { it.create("e1") }
            listOf(
                ViewModelProvider.create(store, factory, extras)[LibraryViewModel::class],
                ViewModelProvider.create(store, factory, forPages)[ReaderViewModel::class],
                ViewModelProvider.create(store, factory, forEpub)[EpubReaderViewModel::class],
                ViewModelProvider.create(store, factory, forMarks)[EpubMarksViewModel::class],
            )
        }

        assertEquals(4, built.size)
        built.forEach(::assertNotNull)
    }
}
