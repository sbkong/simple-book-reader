package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.annotate.Lifted
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.Touched
import com.irochi.simplebookreader.app.annotate.liftedAs
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What a finger or pen that has lifted from the page comes to. */
class LiftedAsTest {
    private fun touch(mere: Boolean, onTape: Boolean = false) = Touched(mere) { onTape }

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
        assertEquals(Lifted.TEXT_MARKED, liftedAs(Tool.TEXT_HIGHLIGHTER, touch(mere = false)))
    }
}
