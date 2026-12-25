package com.irochi.simplebookreader.app.reader

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.ChoiceRow
import com.irochi.simplebookreader.app.common.FullScreenRow
import com.irochi.simplebookreader.app.common.OpenBooksSwitch
import com.irochi.simplebookreader.app.common.LocalMarkingChanged
import com.irochi.simplebookreader.app.common.PenHabitRow
import com.irochi.simplebookreader.app.common.SwitchRow
import com.irochi.simplebookreader.app.common.Switched
import com.irochi.simplebookreader.app.common.ThemeRows
import com.irochi.simplebookreader.app.common.TurnRows
import com.irochi.simplebookreader.app.common.habitOf
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode

/**
 * The rows of one quick setting, the choice in effect plain to see: the same in the menu over a book
 * and in the settings. [onPicked] is told once a choice is made, as a menu wants to close then.
 * A setting that cannot be chosen here has no rows: one of a book's layout where no book is open.
 */
@Composable
fun QuickRows(item: QuickItem, onPicked: () -> Unit = {}) {
    val habit = habitOf(item)
    val layout = LocalLayoutChoice.current
    when {
        habit != null -> PenHabitRow(habit, onPicked)
        item == QuickItem.THEME -> ThemeRows(onPicked)
        item == QuickItem.TURN_EFFECT -> TurnRows(onPicked)
        item == QuickItem.FULL_SCREEN -> FullScreenRow(onPicked)
        item == QuickItem.OPEN_BOOKS -> OpenBooksSwitch(onPicked)
        layout != null -> LayoutRows(item, Picking(layout, onPicked))
    }
}

/** The layout being chosen for, and what is told once a choice is made. */
private class Picking(val of: LayoutChoice, val onPicked: () -> Unit) {
    fun pick(change: ViewChoices.() -> Unit) {
        of.choices.change()
        onPicked()
    }
}

/**
 * The rows of a setting that is about how the book is laid out. Where what is not as books come
 * is to be told, as among a book's own settings, a row says how it comes.
 */
@Composable
private fun LayoutRows(item: QuickItem, picking: Picking) {
    val telling = LocalMarkingChanged.current
    rowsOf(item, picking.of.layout, picking.of.comes).forEach { row -> RowOf(row.telling(telling), picking) }
}

/** One row: a switch for what is on or off, and otherwise one of several to choose among. */
@Composable
private fun RowOf(row: LayoutRow, picking: Picking) {
    val named = stringResource(row.label)
    val pick = { picking.pick(row.change) }
    if (row.switched == null) ChoiceRow(named, row.on, row.comesSo, pick) else SwitchRow(named, row.switched) { pick() }
}

/**
 * One row of a setting of the layout: what it is called, whether it is in effect, and what
 * choosing it does. One of several to choose among knows whether it is the one the layout
 * [comesSo] while another is chosen; one that is on or off is [switched].
 */
private class LayoutRow(
    val label: Int,
    val on: Boolean,
    val comesSo: Boolean = false,
    val switched: Switched? = null,
    val change: ViewChoices.() -> Unit,
) {
    /** The same row, saying how it comes only where that is [told]. */
    fun telling(told: Boolean) = LayoutRow(label, on, comesSo && told, switched?.telling(told), change)
}

/**
 * The rows of [item] for a book laid out as [layout] is, each measured against how the layout
 * [comes]; none for a setting that is not about the layout.
 */
private fun rowsOf(item: QuickItem, layout: ReadingLayout, comes: ReadingLayout): List<LayoutRow> = when (item) {
    QuickItem.VIEW_MODE -> modeRows(layout, comes)
    QuickItem.FIT -> fitRows(layout, comes)
    QuickItem.COVER_ALONE -> listOf(coverRow(layout, comes))
    QuickItem.RIGHT_TO_LEFT -> listOf(directionRow(layout, comes))
    QuickItem.CROP_MARGINS -> listOf(marginsRow(layout, comes))
    else -> emptyList()
}

/** How many pages are on screen, and whether they are turned or scrolled. Facing pages keep their cover as it is. */
private fun modeRows(layout: ReadingLayout, comes: ReadingLayout): List<LayoutRow> {
    val facing = ViewMode.Spread(coverAloneIn(layout) ?: true)
    // Facing pages are one way of showing a book, whether their cover stands alone or not.
    val another = layout.mode::class != comes.mode::class
    return listOf(
        R.string.view_single to ViewMode.SinglePage,
        R.string.view_spread to facing,
        R.string.view_sliding to ViewMode.SlidingSpread,
        R.string.view_continuous to ViewMode.Continuous,
    ).map { (label, mode) ->
        val asItComes = mode::class == comes.mode::class
        LayoutRow(label, on = layout.mode == mode, comesSo = asItComes && another) { show(mode) }
    }
}

/** Whether a page is first shown whole, or as wide as the screen. */
private fun fitRows(layout: ReadingLayout, comes: ReadingLayout): List<LayoutRow> =
    listOf(R.string.view_fit_page to PageFit.WHOLE_PAGE, R.string.view_fit_width to PageFit.WIDTH).map { (label, fit) ->
        LayoutRow(label, on = layout.fit == fit, comesSo = fit == comes.fit && layout.fit != comes.fit) { fit(fit) }
    }

/** Only facing pages have a cover that may stand alone: for any other layout the row is there but cannot be chosen. */
private fun coverRow(layout: ReadingLayout, comes: ReadingLayout): LayoutRow {
    val alone = coverAloneIn(layout)
    // Facing pages come with their cover alone, unless the layout they come as says otherwise.
    val switched = Switched(on = alone == true, comes = coverAloneIn(comes) ?: true, enabled = alone != null)
    return LayoutRow(R.string.view_cover_alone, switched.on, switched = switched) {
        show(ViewMode.Spread(coverAlone = alone == false))
    }
}

private fun directionRow(layout: ReadingLayout, comes: ReadingLayout): LayoutRow {
    val leftward = layout.direction == PageTurnDirection.RIGHT_TO_LEFT
    val other = if (leftward) PageTurnDirection.LEFT_TO_RIGHT else PageTurnDirection.RIGHT_TO_LEFT
    val switched = Switched(leftward, comes = comes.direction == PageTurnDirection.RIGHT_TO_LEFT)
    return LayoutRow(R.string.view_right_to_left, leftward, switched = switched) { read(other) }
}

private fun marginsRow(layout: ReadingLayout, comes: ReadingLayout): LayoutRow {
    val cut = layout.cropMargins
    val switched = Switched(cut, comes = comes.cropMargins)
    return LayoutRow(R.string.view_crop_margins, cut, switched = switched) { cropMargins(!cut) }
}

/** Whether the cover stands alone, where pages face each other; null for any other layout. */
private fun coverAloneIn(layout: ReadingLayout): Boolean? = (layout.mode as? ViewMode.Spread)?.coverAlone
