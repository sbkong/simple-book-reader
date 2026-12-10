package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.common.ErasedHidden
import com.irochi.simplebookreader.app.common.Once
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.FileMark
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OnceTest {
    @Test
    fun `the work is done the first time it is asked for and never again`() = runTest {
        var times = 0
        val once = Once { times++ }
        assertEquals(0, times, "not before anyone asks")

        once.done()
        once.done()

        assertEquals(1, times)
    }

    @Test
    fun `whoever asks while the work is being done waits for it`() = runTest(UnconfinedTestDispatcher()) {
        val gate = CompletableDeferred<Unit>()
        var times = 0
        val once = Once {
            times++
            gate.await()
        }

        val first = launch { once.done() }
        val second = launch { once.done() }
        assertFalse(second.isCompleted)

        gate.complete(Unit)
        assertTrue(first.isCompleted && second.isCompleted)
        assertEquals(1, times)
    }

    @Test
    fun `work that failed is tried again by the next one who asks`() = runTest {
        var times = 0
        val once = Once {
            times++
            check(times > 1) { "the first try fails" }
        }

        assertThrows(IllegalStateException::class.java) { kotlinx.coroutines.runBlocking { once.done() } }
        once.done()
        once.done()

        assertEquals(2, times)
    }

    @Test
    fun `what the reader erased of the file's own is hidden once, before anything is drawn`() = runTest {
        val book = BookId("b1")
        val journal = InMemoryJournal()
        val file = FakeAnnotationFile()
        journal.erased[book] = setOf(FileMark(PageIndex(0), 1))
        journal.erased[BookId("other")] = setOf(FileMark(PageIndex(3), 0))
        val hidden = ErasedHidden(file, journal, book)
        assertEquals(emptySet<FileMark>(), file.hidden)

        hidden.done()
        assertEquals(setOf(FileMark(PageIndex(0), 1)), file.hidden)

        journal.erased[book] = emptySet()
        hidden.done()
        assertEquals(setOf(FileMark(PageIndex(0), 1)), file.hidden, "the journal is not gone to again")
    }
}
