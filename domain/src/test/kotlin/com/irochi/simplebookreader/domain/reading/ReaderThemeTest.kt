package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class ReaderThemeTest {
    @Test
    fun `following the device means dark when the device is dark and light when it is not`() {
        assertEquals(Paper.DARK, ReaderTheme.SYSTEM.paper(systemIsDark = true))
        assertEquals(Paper.LIGHT, ReaderTheme.SYSTEM.paper(systemIsDark = false))
    }

    @Test
    fun `a look the reader chose wins over the device's setting`() {
        assertEquals(Paper.LIGHT, ReaderTheme.LIGHT.paper(systemIsDark = true))
        assertEquals(Paper.DARK, ReaderTheme.DARK.paper(systemIsDark = false))
        assertEquals(Paper.SEPIA, ReaderTheme.SEPIA.paper(systemIsDark = true))
        assertEquals(Paper.SEPIA, ReaderTheme.SEPIA.paper(systemIsDark = false))
    }

    @Test
    fun `how strongly the bars show is from a fifth to all, and full for anything that is no number`() {
        assertEquals(BarStrength(50), BarStrength.of("50"))
        assertEquals(BarStrength.FULL, BarStrength.of(null))
        assertEquals(BarStrength.FULL, BarStrength.of("faint"))
        assertEquals(BarStrength(BarStrength.FAINTEST), BarStrength.of("3"), "never fainter than can be found again")
        assertEquals(BarStrength.FULL, BarStrength.of("250"))
        assertEquals(0.75f, BarStrength(75).share, 0.0001f)
        assertEquals(BarStrength(63), BarStrength.ofShare(0.634f))
        assertEquals(BarStrength(20), BarStrength.ofShare(0f))
        assertEquals(BarStrength.FULL, BarStrength.ofShare(1.4f))
    }

    @Test
    fun `a strength outside what is allowed cannot be made`() {
        assertThrows(IllegalArgumentException::class.java) { BarStrength(19) }
        assertThrows(IllegalArgumentException::class.java) { BarStrength(101) }
    }

    @Test
    fun `what floats above and below is set by itself, and one number written alone is both`() {
        val chosen = BarStrengths(above = BarStrength(40), below = BarStrength(90))
        assertEquals("40,90", chosen.written())
        assertEquals(chosen, BarStrengths.of(chosen.written()))
        assertEquals(BarStrengths(BarStrength(60), BarStrength(60)), BarStrengths.of("60"), "as it was kept before")
        assertEquals(BarStrengths(), BarStrengths.of(null))
        assertEquals(BarStrengths(BarStrength(40), BarStrength.FULL), BarStrengths.of("40,nothing"))
    }
}
