package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

/**
 * A menu that opens over the screen from what it is put beside, which is what was touched: it
 * unfolds from there and folds back into it. Its plate throws the shadow everything that floats
 * throws, the same on either side wherever the menu opens, and has room around it for that.
 * A touch outside it, or going back, asks for it to be shut.
 */
@Composable
fun FloatMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val fold = unfolded(expanded) ?: return
    // While it folds away it takes no touches: the reader is not kept waiting for it to be gone.
    val taking = PopupProperties(focusable = expanded)
    Popup(remember(fold) { UnderWhatWasTouched(fold) }, onDismissRequest, taking) {
        val plate = Modifier.padding(horizontal = SHADOW_ROOM.dp, vertical = ROWS_EDGE.dp)
        val shown = fold.on(plate).floatShadow(MenuDefaults.shape, Lift.WINDOW)
        Surface(shown, MenuDefaults.shape, MenuDefaults.containerColor, tonalElevation = MenuDefaults.TonalElevation) {
            val rows = Modifier.width(IntrinsicSize.Max).widthIn(NARROWEST.dp, WIDEST.dp)
            Column(rows.verticalScroll(rememberScrollState()).padding(vertical = ROWS_EDGE.dp), content = content)
        }
    }
}

/**
 * Puts a menu under what was touched, its left edge on that one's left: where it would leave the
 * window there, its right edge on that one's right, or over it; and never out of the window.
 */
internal class UnderWhatWasTouched(private val fold: Unfolded) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = menuPlace(anchorBounds, windowSize, popupContentSize).also {
        fold.growsFrom(anchorBounds, it, popupContentSize)
    }
}

/** Where a menu of size [menu] goes beside what was [touched], in a [window]. */
internal fun menuPlace(touched: IntRect, window: IntSize, menu: IntSize): IntOffset {
    val across = if (touched.left + menu.width <= window.width) touched.left else touched.right - menu.width
    val down = if (touched.bottom + menu.height <= window.height) touched.bottom else touched.top - menu.height
    val furthestRight = (window.width - menu.width).coerceAtLeast(0)
    val furthestDown = (window.height - menu.height).coerceAtLeast(0)
    return IntOffset(across.coerceIn(0, furthestRight), down.coerceIn(0, furthestDown))
}

/** The room beside the plate that its shadow is drawn in. */
private const val SHADOW_ROOM = 10

/** Between the plate's edge and its first and last row, and the room above and below the plate for its shadow. */
private const val ROWS_EDGE = 8

/** A menu is no narrower and no wider than the toolkit's menus are. */
private const val NARROWEST = 112
private const val WIDEST = 280
