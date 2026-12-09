package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.reader.Doors
import com.irochi.simplebookreader.app.reader.unlock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What happens to a protected book and its password when the reader types it. */
class UnlockingTest {
    private val done = mutableListOf<String>()
    private val doors = Doors(
        open = { password -> (password == RIGHT).also { done += "open" } },
        removeProtection = { password -> (password == RIGHT).also { done += "remove" } },
        keep = { done += "keep $it" },
    )

    @Test
    fun theRightPasswordOpensTheBookAndIsKeptWhileItStaysOpen() = runTest {
        assertTrue(doors.unlock(RIGHT, forGood = false))

        assertEquals(listOf("open", "keep $RIGHT"), done)
    }

    @Test
    fun aWrongPasswordOpensNothingAndIsNotKept() = runTest {
        assertFalse(doors.unlock("a guess", forGood = false))

        assertEquals(listOf("open"), done)
    }

    @Test
    fun forGoodTheProtectionIsTakenOffFirstAndNoPasswordIsKept() = runTest {
        assertTrue(doors.unlock(RIGHT, forGood = true))

        assertEquals(listOf("remove", "open"), done)
    }

    @Test
    fun forGoodAWrongPasswordLeavesTheBookShut() = runTest {
        assertFalse(doors.unlock("a guess", forGood = true))

        assertEquals("the book is not even tried", listOf("remove"), done)
    }

    private companion object {
        const val RIGHT = "reader"
    }
}
