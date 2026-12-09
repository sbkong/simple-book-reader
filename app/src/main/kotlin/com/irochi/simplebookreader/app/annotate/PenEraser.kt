package com.irochi.simplebookreader.app.annotate

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize

/**
 * While [active], a pen put down with its side button held erases what it passes over, whatever
 * tool is in hand, and so does the eraser end of a pen that has one. The touch is kept from
 * everything under this, so nothing is drawn with it. On a Galaxy tablet the S Pen's button is
 * reported as the pen's first button. Compose calls that the primary button, the same as a
 * mouse's; a pen's tip alone never reports one, so on a pen it can only be the side button.
 */
@Composable
internal fun Modifier.penErases(active: Boolean, onErase: (Offset, IntSize) -> Unit): Modifier {
    val erase by rememberUpdatedState(onErase)
    if (!active) return this
    return pointerInput(Unit) {
        val erasing = ErasingPens()
        awaitPointerEventScope {
            while (true) {
                // Seen before anything inside, so a touch taken here never reaches the pen or the page.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                erasing.taken(event.changes, event.buttons.isPrimaryPressed).forEach { erase(it, size) }
            }
        }
    }
}

/** Remembers which pens on the screen are erasing, from the moment they touch until they lift. */
internal class ErasingPens {
    private val erasing = mutableSetOf<PointerId>()

    /** Keeps the touches that erase to itself and returns where each of them is now. */
    fun taken(changes: List<PointerInputChange>, buttonHeld: Boolean): List<Offset> =
        changes.filter { erases(it, buttonHeld) }.map {
            it.consume()
            it.position
        }

    private fun erases(touch: PointerInputChange, buttonHeld: Boolean): Boolean {
        if (touch.changedToDown() && startsErasing(touch.type, buttonHeld)) erasing += touch.id
        val mine = touch.id in erasing
        if (mine && !touch.pressed) erasing -= touch.id
        return mine
    }

    /** The button counts when the pen touches; pressing it in the middle of a line changes nothing. */
    private fun startsErasing(type: PointerType, buttonHeld: Boolean): Boolean =
        type == PointerType.Eraser || (type == PointerType.Stylus && buttonHeld)
}

