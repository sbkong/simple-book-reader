package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TurnEffectTest {
    @Test
    fun `the effect is the sliding one until the reader chooses`() {
        assertEquals(TurnEffect.SLIDE, TurnEffect.DEFAULT)
        assertEquals(TurnEffect.DEFAULT, TurnEffect.named(null))
        assertEquals(TurnEffect.DEFAULT, TurnEffect.named("something a later version wrote"))
    }

    @Test
    fun `a saved effect is read back by its name`() {
        TurnEffect.entries.forEach { assertEquals(it, TurnEffect.named(it.name)) }
    }

    @Test
    fun `going on the next page comes from where the book continues`() {
        val from = PageIndex(3)
        val on = PageIndex(4)

        assertEquals(Side.RIGHT, sideEnteredFrom(from, on, PageTurnDirection.LEFT_TO_RIGHT))
        assertEquals(Side.LEFT, sideEnteredFrom(from, on, PageTurnDirection.RIGHT_TO_LEFT))
    }

    @Test
    fun `going back the page comes from the other side`() {
        val from = PageIndex(3)
        val back = PageIndex(1)

        assertEquals(Side.LEFT, sideEnteredFrom(from, back, PageTurnDirection.LEFT_TO_RIGHT))
        assertEquals(Side.RIGHT, sideEnteredFrom(from, back, PageTurnDirection.RIGHT_TO_LEFT))
    }
}
