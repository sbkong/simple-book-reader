package com.irochi.simplebookreader.domain.reading

import org.junit.jupiter.api.Assertions.assertEquals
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
    fun `how strongly the bars show is one of four strengths, and full for anything else written down`() {
        assertEquals(listOf(100, 75, 50, 25), BarStrength.entries.map { it.percent })
        assertEquals(BarStrength.HALF, BarStrength.of("50"))
        assertEquals(BarStrength.FAINT, BarStrength.of("25"))
        assertEquals(BarStrength.FULL, BarStrength.of(null))
        assertEquals(BarStrength.FULL, BarStrength.of("60"))
        assertEquals(0.75f, BarStrength.STRONG.share, 0.0001f)
        assertEquals(1f, BarStrength.FULL.share, 0.0001f)
    }
}
