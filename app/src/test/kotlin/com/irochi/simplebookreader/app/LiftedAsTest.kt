package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.Lifted
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.Touched
import com.irochi.simplebookreader.app.annotate.liftedAs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What a finger or pen that has lifted from the page comes to. */
class LiftedAsTest {
    private fun touch(mere: Boolean, shutAPanel: Boolean = false, onTape: Boolean = false) =
        Touched(mere, shutAPanel) { onTape }

    @Test
    fun `a mere touch that shut a panel leaves nothing, whatever is in hand and even on a tape`() {
        listOf(Tool.PEN, Tool.HIGHLIGHTER, Tool.TAPE, Tool.TEXT_HIGHLIGHTER).forEach { tool ->
            assertEquals(Lifted.NOTHING, liftedAs(tool, touch(mere = true, shutAPanel = true)), "$tool")
            assertEquals(Lifted.NOTHING, liftedAs(tool, touch(mere = true, shutAPanel = true, onTape = true)), "$tool")
        }
    }

    @Test
    fun `a line drawn with the touch that shut a panel is kept as any other`() {
        assertEquals(Lifted.LINE, liftedAs(Tool.PEN, touch(mere = false, shutAPanel = true)))
        assertEquals(Lifted.TEXT_MARKED, liftedAs(Tool.TEXT_HIGHLIGHTER, touch(mere = false, shutAPanel = true)))
    }

    @Test
    fun `a mere touch on a tape turns it over, and with the tape in hand a mere touch never lays a tape`() {
        assertEquals(Lifted.TAPE_TURNED, liftedAs(Tool.PEN, touch(mere = true, onTape = true)))
        assertEquals(Lifted.TAPE_TURNED, liftedAs(Tool.TAPE, touch(mere = true, onTape = false)))
    }

    @Test
    fun `a mere touch off any tape is a dot of the pen in hand`() {
        assertEquals(Lifted.LINE, liftedAs(Tool.PEN, touch(mere = true)))
        assertEquals(Lifted.TEXT_MARKED, liftedAs(Tool.TEXT_HIGHLIGHTER, touch(mere = true)))
    }

    @Test
    fun `a line is a line even where it began on a tape`() {
        assertEquals(Lifted.LINE, liftedAs(Tool.HIGHLIGHTER, touch(mere = false, onTape = true)))
        assertEquals(Lifted.LINE, liftedAs(Tool.TAPE, touch(mere = false)))
    }
}
