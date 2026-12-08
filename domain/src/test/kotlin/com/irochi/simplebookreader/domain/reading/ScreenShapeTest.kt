package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ScreenShapeTest {
    private val openBook = ReadingLayout.DEFAULT.copy(mode = ViewMode.Spread(coverAlone = true))

    @Test
    fun `a new book starts as an open book on a tablet held sideways`() {
        assertEquals(openBook, ReadingLayout.startingOn(ScreenShape(1280, 800)))
        assertEquals(openBook, ReadingLayout.startingOn(ScreenShape(840, 600)))
    }

    @Test
    fun `a new book starts with one page on a phone or a tablet held upright`() {
        assertEquals(ReadingLayout.DEFAULT, ReadingLayout.startingOn(ScreenShape(800, 1280)))
        assertEquals(ReadingLayout.DEFAULT, ReadingLayout.startingOn(ScreenShape(839, 400)))
        assertEquals(ReadingLayout.DEFAULT, ReadingLayout.startingOn(ScreenShape(900, 900)))
        assertEquals(ReadingLayout.DEFAULT, ReadingLayout.startingOn(ScreenShape(411, 891)))
    }
}
