package com.irochi.simplebookreader.app.annotate

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.PageIndex
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Where on screen the box around what is picked stands, so that the bar for it can be put beside
 * it. The page that has the box says where it is; the area the bar lies in says where itself is.
 */
@Stable
internal class SelectionSpot {
    /** The box around what is picked, measured from the corner of the whole screen; null when nothing is picked. */
    var box: Rect? by mutableStateOf(null)
        private set

    /** The area the bar is placed in, measured the same way. */
    var area: Rect by mutableStateOf(Rect.Zero)

    private var owner: PageIndex? = null

    /**
     * A page says where its box is now, or with null that it has none. A page without one does not
     * take another's away.
     */
    fun seen(page: PageIndex, on: Rect?) {
        if (on != null) owner = page
        if (owner == page) box = on
    }

    /** The box measured from the corner of the area the bar lies in. */
    fun boxInArea(): Rect? = box?.translate(-area.left, -area.top)
}

/** Null where there is no bar to place, as on a page shown by itself in a test. */
internal val LocalSelectionSpot = compositionLocalOf<SelectionSpot?> { null }

/**
 * Where the bar goes in its area: just above the box around what is picked, centred on it; below
 * it when there is no room above; and at the top of the area, in the middle, when there is room
 * in neither place or nothing is picked. It never leaves the area sideways.
 */
internal fun barPlace(box: Rect?, bar: IntSize, area: IntSize, gap: Int): IntOffset {
    val furthest = max(area.width - bar.width, 0)
    if (box == null) return IntOffset(furthest / 2, gap)
    val x = (box.center.x - bar.width / 2f).roundToInt().coerceIn(0, furthest)
    val above = (box.top - gap - bar.height).roundToInt()
    val below = (box.bottom + gap).roundToInt()
    return when {
        above >= 0 -> IntOffset(x, above)
        below + bar.height <= area.height -> IntOffset(x, below)
        else -> IntOffset(furthest / 2, gap)
    }
}

/** Places the bar beside the box [spot] knows of. */
internal fun Modifier.besideSelection(spot: SelectionSpot): Modifier = layout { measurable, constraints ->
    val bar = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val area = IntSize(constraints.maxWidth, constraints.maxHeight)
    layout(bar.width, bar.height) {
        bar.place(barPlace(spot.boxInArea(), IntSize(bar.width, bar.height), area, BAR_GAP.dp.roundToPx()))
    }
}

private const val BAR_GAP = 12
