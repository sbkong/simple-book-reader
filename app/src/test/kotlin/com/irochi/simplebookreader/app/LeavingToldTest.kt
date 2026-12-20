package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.epub.LeavingTold
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.Side
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LeavingToldTest {
    private val place = EpubLocation("{\"href\":\"c1.xhtml\"}", 0.1f)
    private val session = FakeEpubSession()
    private val told = LeavingTold(session)

    @Test
    fun eachTimeThePagesAreSentToAnotherPlaceItIsToldThatTheyLeaveAndTheyAreSentThere() = runTest {
        val leavings = mutableListOf<Unit>()
        val listening = launch(UnconfinedTestDispatcher(testScheduler)) { told.leaving.toList(leavings) }

        told.goTo("c2.xhtml")
        assertEquals(1, leavings.size)
        told.goToProgress(0.8f)
        assertEquals(2, leavings.size)
        told.returnTo(place)
        assertEquals(3, leavings.size)
        told.finding.showFound(place)
        assertEquals(4, leavings.size)

        assertEquals(listOf("c2.xhtml"), session.wentTo)
        assertEquals(listOf(0.8f), session.wentToProgress)
        assertEquals(listOf(place), session.returnedTo)
        assertEquals(listOf(place), session.shownFound)
        listening.cancel()
    }

    @Test
    fun whatSendsThePagesNowhereTellsNothingAndEverythingElseIsTheSessionsOwn() = runTest {
        val leavings = mutableListOf<Unit>()
        val listening = launch(UnconfinedTestDispatcher(testScheduler)) { told.leaving.toList(leavings) }

        told.finding.clearFound()
        assertTrue("a turn is told of by whoever turns", told.turn(Side.RIGHT))

        assertTrue(leavings.isEmpty())
        assertEquals(listOf(Side.RIGHT), session.turned)
        assertEquals(session.ink, told.ink)
        listening.cancel()
    }
}
