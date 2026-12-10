package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TurnEffectTest {
    @Test
    fun `pages turn over like a book's until the reader chooses`() {
        assertEquals(TurnEffect.FLIP, TurnEffect.DEFAULT)
        assertEquals(TurnEffect.DEFAULT, TurnEffect.named(null))
        assertEquals(TurnEffect.DEFAULT, TurnEffect.named("something a later version wrote"))
    }

    @Test
    fun `a saved effect is read back by its name`() {
        TurnEffect.entries.forEach { assertEquals(it, TurnEffect.named(it.name)) }
    }
}
