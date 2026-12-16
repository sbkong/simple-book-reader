package com.irochi.simplebookreader.app.annotate

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.stylusHoverIcon
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.annotation.Pens

/**
 * Where a pen is held just over the page with the eraser or the selection tool in hand, the
 * device shows that tool's picture in place of its own pointer, as Samsung Notes does: the eraser,
 * or the loop or the frame the selection tool is set to. With any other tool nothing is changed,
 * but for this: a pen held with its side button pressed, or turned to its eraser end, would rub
 * out if it touched, whatever tool is in hand, and so it shows the eraser. With the selection
 * tool in hand the button takes away from what is picked instead, and the loop or the frame is
 * shown with a minus at its upper right.
 */
@Composable
internal fun Modifier.toolPointer(tool: Tool, pens: Pens): Modifier {
    var rubs by remember { mutableStateOf(false) }
    val shown = glyphPointedWith(tool, pens, rubs)
    val density = LocalDensity.current
    val pointer = remember(shown, density) { shown?.let { pointerOf(it, density) } }
    val watched = if (tool == Tool.NONE) this else penWatched { rubs = it }
    return if (pointer == null) watched else watched.stylusHoverIcon(pointer, overrideDescendants = true)
}

/**
 * The tool whose picture a pen over the page shows; null when the device's own pointer is left as
 * it is. With [penRubs], the pen's button is held or it is turned to its eraser end: that rubs
 * out with any tool but the selection tool, which stays in hand and takes away instead.
 */
internal fun toolPointedWith(inHand: Tool, penRubs: Boolean): Tool? = when {
    inHand == Tool.NONE -> null
    inHand == Tool.SELECT -> Tool.SELECT
    penRubs -> Tool.ERASER
    inHand == Tool.ERASER -> inHand
    else -> null
}

/** The picture a pen over the page shows; the selection tool's has a minus while it takes away. */
internal fun glyphPointedWith(inHand: Tool, pens: Pens, penRubs: Boolean): Glyph? {
    val tool = toolPointedWith(inHand, penRubs) ?: return null
    val glyph = glyphOf(tool, pens)
    return if (tool == Tool.SELECT && penRubs) MINUS[glyph] ?: glyph else glyph
}

private val MINUS = mapOf(Glyph.SELECT to Glyph.SELECT_MINUS, Glyph.SELECT_BOX to Glyph.SELECT_BOX_MINUS)

/** Tells [onSeen], whenever a pen moves over this or on it, whether that pen would rub out. */
private fun Modifier.penWatched(onSeen: (rubs: Boolean) -> Unit): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            // Only looked at, before anyone else and without keeping it: the touch goes on to whoever takes it.
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val gone = event.type == PointerEventType.Exit
            penRubs(event.changes.map { it.type }, event.buttons.isPrimaryPressed, gone)?.let(onSeen)
        }
    }
}

/**
 * Whether the pen among these touches would rub out: it is turned to its eraser end, or its side
 * button is held. Null when no pen is among them, which says nothing about the pen. A pen that
 * has [gone] from over the page rubs nothing out: when it comes back it is not shown, for the
 * moment before it is first seen to move, with the eraser it had when it left.
 */
internal fun penRubs(touches: List<PointerType>, buttonHeld: Boolean, gone: Boolean = false): Boolean? = when {
    gone -> false
    PointerType.Eraser in touches -> true
    PointerType.Stylus in touches -> buttonHeld
    else -> null
}

/** A pointer that is [glyph], with its middle where the pen points. */
private fun pointerOf(glyph: Glyph, density: Density): PointerIcon {
    val picture = pointerPicture(glyph, density)
    val middle = picture.width / 2f
    return PointerIcon(android.view.PointerIcon.create(picture.asAndroidBitmap(), middle, middle))
}

/** [glyph] drawn small in grey on nothing, as it is shown under a pen held over the page. */
internal fun pointerPicture(glyph: Glyph, density: Density): ImageBitmap {
    val side = with(density) { POINTER.dp.roundToPx() }
    val picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888).asImageBitmap()
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(picture), Size(side.toFloat(), side.toFloat())) {
        drawGlyph(glyph, GlyphColors(GREY, GREY))
    }
    return picture
}

/** As large as the pointer Samsung Notes shows, on a tablet. */
private const val POINTER = 22
private const val GREY_ARGB = 0xFF6B6B6B
private val GREY = Color(GREY_ARGB)
