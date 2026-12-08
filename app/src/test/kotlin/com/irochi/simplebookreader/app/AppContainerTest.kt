package com.irochi.simplebookreader.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.data.LibraryStorage
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportResult
import com.irochi.simplebookreader.domain.library.PageCount
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The real wiring, as far as it can run on a PC: the PDF engine itself only runs on a device. */
@RunWith(RobolectricTestRunner::class)
class AppContainerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val storage = LibraryStorage.inMemory(context)
    private val container = AppContainer.withEngines(context, storage)

    @After
    fun tearDown() = storage.close()

    @Test
    fun bothKindsOfBookAreAcceptedForImport() = runBlocking {
        val gone = "file:///does/not/exist"

        assertEquals(ImportResult.Unreadable, container.importBook(ImportCandidate("a.pdf", gone)))
        assertEquals(ImportResult.Unreadable, container.importBook(ImportCandidate("a.epub", gone)))
        assertEquals(ImportResult.Unsupported, container.importBook(ImportCandidate("a.mobi", gone)))
    }

    @Test
    fun anEpubWhoseFileIsMissingCannotBeOpened() = runBlocking {
        val lost = Book(BookId("lost"), "Lost", BookFormat.EPUB, PageCount(1), addedAt = 1L)

        assertNull(container.openEpub(lost, null))
    }
}
