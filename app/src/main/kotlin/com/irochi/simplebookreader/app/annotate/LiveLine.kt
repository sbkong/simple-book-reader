package com.irochi.simplebookreader.app.annotate

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntSize
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.reading.Paper
import kotlin.math.roundToInt

/**
 * A line being drawn the ordinary way: where it has run, the tool that draws it, the paper it is
 * drawn on, and how what is drawn lies on its page there.
 */
internal class LiveLine(
    val spots: List<Offset>,
    val tool: Tool,
    val paper: Paper = Paper.LIGHT,
    val laid: InkLaid = InkLaid.WITH_ITS_PAGE,
)

/** What a tool leaves on a page of a line given in the pixels of the page's picture, which is so large. */
internal typealias LinesOf = (Tool, DrawnLine, IntSize) -> List<PageAnnotation>

/**
 * The line being drawn the ordinary way, shown as what it will be kept as if the pen lifts now:
 * [linesOf] makes of it what the tool leaves on this page, and that is drawn as kept lines are,
 * on this paper. So a line looks, while it is drawn, as it will once it is kept: a highlighter's
 * multiplied with the page, a tape as a band with its pattern. Nothing is drawn beyond the page.
 */
internal fun DrawScope.drawLive(live: LiveLine?, linesOf: LinesOf, place: PagePlacement) {
    if (live == null) return
    val picture = IntSize(size.width.roundToInt(), size.height.roundToInt())
    val kept = live.laid.asDrawnOn(live.paper, linesOf(live.tool, DrawnLine(live.spots, lifted = false), picture))
    clipRect { kept.forEach { draw(it, place) } }
}
