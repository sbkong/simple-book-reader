package com.irochi.simplebookreader.app.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.reading.Pinch
import com.irochi.simplebookreader.domain.reading.PixelSize
import com.irochi.simplebookreader.domain.reading.Zoom
import com.irochi.simplebookreader.domain.reading.ZoomFrame

/**
 * How the long column of pages is enlarged: by how much, and how far it has been dragged
 * sideways. It is enlarged from the middle of its top edge; up and down it is not dragged but
 * scrolled, as it is when it is not enlarged.
 */
internal class ColumnZoom {
    var zoom by mutableStateOf(Zoom.NONE)
        private set

    /**
     * Fingers moved over a column that takes up [area]. Returns how far the column must scroll, in
     * its own pixels, for what was under the fingers to stay under them.
     */
    fun moved(step: ColumnStep, area: IntSize): Float {
        val room = PixelSize(area.width, area.height)
        val before = zoom.scale
        val fromMiddle = step.focus.x - area.width / 2f
        zoom = zoom.changedBy(Pinch(step.zoom, step.pan.x, 0f, fromMiddle, 0f), ZoomFrame(room, room))
        return step.focus.y * (1 / before - 1 / zoom.scale) - step.pan.y / zoom.scale
    }

    /** One finger dragged the column [sideways] by so many pixels; it goes no further than its edge. */
    fun dragged(sideways: Float, area: IntSize) {
        check(moved(ColumnStep(pan = Offset(sideways, 0f)), area) == 0f) { "A drag sideways scrolls nothing" }
    }
}

/** One step of fingers on the column: how their spread changed, how far they moved, and where they are. */
internal class ColumnStep(val zoom: Float = 1f, val pan: Offset = Offset.Zero, val focus: Offset = Offset.Zero)
