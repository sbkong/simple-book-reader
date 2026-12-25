package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.irochi.simplebookreader.app.common.Lift
import com.irochi.simplebookreader.app.common.Unfolded
import com.irochi.simplebookreader.app.common.floatShadow
import com.irochi.simplebookreader.app.common.unfolded
import com.irochi.simplebookreader.domain.annotation.BoxSide

/**
 * A panel of settings beside the tool it belongs to, there while it is [open]: it unfolds from
 * its tool and folds back into it. It stays while the reader goes on drawing, and goes when its
 * own close button is touched or another tool is taken.
 */
@Composable
internal fun ToolPopup(open: Boolean, side: BoxSide, onClose: () -> Unit, rows: @Composable () -> Unit) {
    val fold = unfolded(open) ?: return
    val gap = with(LocalDensity.current) { GAP.dp.roundToPx() }
    Popup(
        popupPositionProvider = remember(side, gap, fold) { BesideTheBox(side, gap, fold) },
        onDismissRequest = onClose,
        properties = PopupProperties(focusable = false, dismissOnClickOutside = false),
    ) {
        val round = RoundedCornerShape(ROUND.dp)
        Surface(
            shape = round,
            color = panelLook().panel,
            modifier = fold.on(Modifier.padding(SHADOW.dp))
                .floatShadow(round, Lift.WINDOW)
                .width(PANEL.dp)
                .testTag(AnnotateTags.SETTINGS),
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 6.dp)) { rows() }
        }
    }
}

/** Puts a panel on the side of its tool that faces the page, wherever the tool box is. */
internal class BesideTheBox(
    private val side: BoxSide,
    private val gap: Int,
    private val fold: Unfolded? = null,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset = placeBeside(side, Around(anchorBounds, windowSize, gap), popupContentSize).also {
        fold?.growsFrom(anchorBounds, it, popupContentSize)
    }
}

/** What a panel is placed by: the tool it belongs to, the window it must stay in, and the gap to leave. */
internal class Around(val tool: IntRect, val window: IntSize, val gap: Int)

/**
 * Where a panel of size [panel] goes: under a tool on a box along the top, over one along the
 * bottom, right of one on the left, left of one on the right; and never out of the window.
 */
internal fun placeBeside(side: BoxSide, around: Around, panel: IntSize): IntOffset {
    val tool = around.tool
    val wanted = when (side) {
        BoxSide.TOP -> IntOffset(tool.left, tool.bottom + around.gap)
        BoxSide.BOTTOM -> IntOffset(tool.left, tool.top - around.gap - panel.height)
        BoxSide.LEFT -> IntOffset(tool.right + around.gap, tool.top)
        BoxSide.RIGHT -> IntOffset(tool.left - around.gap - panel.width, tool.top)
    }
    val furthestRight = (around.window.width - panel.width).coerceAtLeast(0)
    val furthestDown = (around.window.height - panel.height).coerceAtLeast(0)
    return IntOffset(wanted.x.coerceIn(0, furthestRight), wanted.y.coerceIn(0, furthestDown))
}

private const val PANEL = 300
private const val ROUND = 28

/** Room around a panel for its shadow, which a popup would otherwise cut off. */
private const val SHADOW = 10
private const val GAP = 4
