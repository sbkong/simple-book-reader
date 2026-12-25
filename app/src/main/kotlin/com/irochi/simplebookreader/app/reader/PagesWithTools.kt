package com.irochi.simplebookreader.app.reader

import androidx.compose.ui.draw.alpha
import com.irochi.simplebookreader.app.common.presence
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.BoxClearance
import com.irochi.simplebookreader.app.annotate.BoxSeat
import com.irochi.simplebookreader.app.annotate.DeskState
import com.irochi.simplebookreader.app.annotate.LocalPagesOnScreen
import com.irochi.simplebookreader.app.annotate.LocalSelectionSpot
import com.irochi.simplebookreader.app.annotate.LocalTouchesOutside
import com.irochi.simplebookreader.app.annotate.PagesOnScreen
import com.irochi.simplebookreader.app.annotate.SelectionBar
import com.irochi.simplebookreader.app.annotate.SelectionSpot
import com.irochi.simplebookreader.app.annotate.Tool
import com.irochi.simplebookreader.app.annotate.ToolBox
import com.irochi.simplebookreader.app.annotate.ToolBoxFrame
import com.irochi.simplebookreader.app.annotate.ToolbarActions
import com.irochi.simplebookreader.app.annotate.TouchesOutside
import com.irochi.simplebookreader.app.annotate.besideSelection
import com.irochi.simplebookreader.app.annotate.tellingTouchesTo
import com.irochi.simplebookreader.app.common.FLOATING_BAR
import com.irochi.simplebookreader.app.common.LocalClearTop
import com.irochi.simplebookreader.app.common.LocalTopGap

/** What the tool box around the pages works with, and whether it is out. */
internal class Tooled(
    val desk: AnnotationDesk,
    val state: DeskState,
    val annotating: Annotating,
    val actions: ToolbarActions,
    val clear: Clear,
) {
    val out: Boolean get() = annotating.on
}

/** What floats over the pages just now, apart from the book's buttons, and must be kept clear of: the bar below. */
internal class Clear(val bottom: Boolean)

/**
 * The pages with the tool box along one side of them while annotating, where the reader last put
 * it, and over the pages the bar for what is picked out with the selection tool.
 */
@Composable
internal fun PagesWithTools(tooled: Tooled, pages: @Composable BoxScope.() -> Unit) {
    val desk = tooled.desk
    val pens = tooled.state.pens
    val outside = remember { TouchesOutside() }
    val spot = remember { SelectionSpot() }
    val onScreen = remember { PagesOnScreen() }
    ToolBoxOnShow(tooled.out, tooled.annotating::start, tooled.annotating::finish)
    LaunchedEffect(tooled.annotating) { tooled.annotating.goOn() }
    CompositionLocalProvider(
        LocalSelectionSpot provides spot,
        LocalTouchesOutside provides outside,
        LocalPagesOnScreen provides onScreen,
    ) {
        // A touch on the tool box or the pages is a touch outside whatever panel is open.
        Box(Modifier.fillMaxSize().tellingTouchesTo(outside)) {
            val seat = BoxSeat(pens.more.side, clearOf(tooled.clear)) {
                desk.set(pens.copy(more = pens.more.copy(side = it)))
            }
            ToolBoxFrame(
                seat = seat,
                box = {
                    presence(tooled.out)?.let { seen ->
                        Box(Modifier.alpha(seen)) { ToolBox(tooled.state, desk, tooled.actions) }
                    }
                },
                over = {
                    Box(Modifier.fillMaxSize().onGloballyPositioned { spot.area = it.boundsInRoot() }) {
                        // The bar for what is picked stands beside it, and at the top when nothing is.
                        presence(tooled.out)?.let { seen ->
                            val beside = Modifier.besideSelection(spot).alpha(seen)
                            SelectionBar(tooled.state, desk, tooled.actions, beside)
                        }
                    }
                },
            ) { Box(Modifier.fillMaxSize(), content = pages) }
        }
    }
}

/** The room the tool box leaves at the top and the bottom for what floats there. */
@Composable
private fun clearOf(clear: Clear): BoxClearance {
    val top = LocalClearTop.current
    val bottom = if (clear.bottom) FLOATING_BAR + PLACE_LABEL.dp else 0.dp
    val gap = LocalTopGap.current?.room?.roundToIntRect()
    return with(LocalDensity.current) { BoxClearance(top.roundToPx(), bottom.roundToPx(), gap) }
}

/** The room the label that says where the reader is takes above the bar at the bottom. */
private const val PLACE_LABEL = 32

/**
 * Whether the reader is annotating. It begins with a tool in hand, the one last used in this book
 * or the pen, and ends with the tool put down. What was drawn is kept as it is drawn.
 */
internal class Annotating(val desk: AnnotationDesk, now: MutableState<Boolean>) {
    var on by now
        private set

    fun start() {
        on = true
        desk.pick(desk.state.value.startingTool)
    }

    fun finish() {
        on = false
        desk.pick(Tool.NONE)
    }

    /**
     * Where the screen was made anew while annotating, as when it is turned, annotating goes on
     * with the tool it begins with, which is the one that was in hand.
     */
    suspend fun goOn() {
        if (!on) return
        // The desk has found out by then which tool that is.
        desk.settled().join()
        if (on && desk.state.value.tool == Tool.NONE) desk.pick(desk.state.value.startingTool)
    }
}
