package com.irochi.simplebookreader.domain.annotation

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The screen is the middle of its page: a line is on screen when some of it lies there. */
class InkScreenTest {
    private val screen = InkScreen(width = 1000f, height = 600f)
    private val third = 1f / InkScreen.SCREENS

    @Test
    fun aLineIsOnScreenWhenAnyOfItLiesInTheMiddleOfThePage() {
        assertTrue(screen.shows(listOf(PagePoint(0.5f, 0.5f))))
        val runningIn = listOf(PagePoint(0.1f, 0.5f), PagePoint(0.4f, 0.5f))
        assertTrue(screen.shows(runningIn), "it runs in from the screen beside")
        assertTrue(screen.shows(listOf(PagePoint(third, third))), "the very corner of the screen")
        assertTrue(screen.shows(listOf(PagePoint(2 * third, 2 * third))), "and the corner across from it")
    }

    @Test
    fun aLineBesideAboveOrBelowTheScreenIsNotOnIt() {
        assertFalse(screen.shows(emptyList()))
        assertFalse(screen.shows(listOf(PagePoint(0.1f, 0.5f), PagePoint(0.3f, 0.5f))), "to the left")
        assertFalse(screen.shows(listOf(PagePoint(0.7f, 0.5f))), "to the right")
        assertFalse(screen.shows(listOf(PagePoint(0.5f, 0.3f))), "above")
        assertFalse(screen.shows(listOf(PagePoint(0.5f, 0.7f))), "below")
    }
}
