package com.irochi.simplebookreader.app

import androidx.compose.ui.input.pointer.PointerType
import com.irochi.simplebookreader.app.annotate.Glyph
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.glyphPointedWith
import com.irochi.simplebookreader.app.annotate.penRubs
import com.irochi.simplebookreader.app.annotate.toolPointedWith
import com.irochi.simplebookreader.domain.annotation.MoreTools
import com.irochi.simplebookreader.domain.annotation.Pens
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** Which tool's picture a pen held over the page shows. */
class ToolPointerTest {
    @Test
    fun `a pen with its button held shows the eraser with every tool but the selection tool`() {
        listOf(Tool.PEN, Tool.HIGHLIGHTER, Tool.TAPE, Tool.ERASER, Tool.STYLE).forEach { inHand ->
            assertEquals(Tool.ERASER, toolPointedWith(inHand, penRubs = true), "$inHand")
        }
        assertEquals(Tool.SELECT, toolPointedWith(Tool.SELECT, penRubs = true))
    }

    @Test
    fun `without the button the eraser and the selection tool show themselves and the rest nothing`() {
        assertEquals(Tool.ERASER, toolPointedWith(Tool.ERASER, penRubs = false))
        assertEquals(Tool.SELECT, toolPointedWith(Tool.SELECT, penRubs = false))
        assertNull(toolPointedWith(Tool.PEN, penRubs = false))
        assertNull(toolPointedWith(Tool.TAPE, penRubs = false))
    }

    @Test
    fun `with the selection tool in hand the button shows the loop or the frame with a minus`() {
        val loop = Pens()
        val frame = Pens(more = MoreTools(boxSelect = true))

        assertEquals(Glyph.SELECT_MINUS, glyphPointedWith(Tool.SELECT, loop, penRubs = true))
        assertEquals(Glyph.SELECT_BOX_MINUS, glyphPointedWith(Tool.SELECT, frame, penRubs = true))
        assertEquals(Glyph.SELECT, glyphPointedWith(Tool.SELECT, loop, penRubs = false))
        assertEquals(Glyph.SELECT_BOX, glyphPointedWith(Tool.SELECT, frame, penRubs = false))
    }

    @Test
    fun `with any other tool the button shows the plain eraser and no button no picture`() {
        assertEquals(Glyph.ERASER, glyphPointedWith(Tool.PEN, Pens(), penRubs = true))
        assertNull(glyphPointedWith(Tool.PEN, Pens(), penRubs = false))
        assertNull(glyphPointedWith(Tool.NONE, Pens(), penRubs = true))
    }

    @Test
    fun `while reading the pointer is left alone even with the button held`() {
        assertNull(toolPointedWith(Tool.NONE, penRubs = true))
        assertNull(toolPointedWith(Tool.NONE, penRubs = false))
    }

    @Test
    fun `a pen rubs out with its button held or turned to its eraser end`() {
        assertEquals(true, penRubs(listOf(PointerType.Stylus), buttonHeld = true))
        assertEquals(false, penRubs(listOf(PointerType.Stylus), buttonHeld = false))
        assertEquals(true, penRubs(listOf(PointerType.Eraser), buttonHeld = false))
        assertEquals(true, penRubs(listOf(PointerType.Touch, PointerType.Stylus), buttonHeld = true))
    }

    @Test
    fun `a pen that has gone from over the page no longer rubs out, even with its button held`() {
        assertEquals(false, penRubs(listOf(PointerType.Stylus), buttonHeld = true, gone = true))
        assertEquals(false, penRubs(listOf(PointerType.Eraser), buttonHeld = false, gone = true))
    }

    @Test
    fun `a finger says nothing about the pen`() {
        assertNull(penRubs(listOf(PointerType.Touch), buttonHeld = true))
        assertNull(penRubs(emptyList(), buttonHeld = false))
    }
}
