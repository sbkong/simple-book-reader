package com.irochi.simplebookreader.app.reader

import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.Chosen
import com.irochi.simplebookreader.app.common.FullScreenRow
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.app.common.PenHabitRow
import com.irochi.simplebookreader.app.common.ThemeRows
import com.irochi.simplebookreader.app.common.TurnRows
import com.irochi.simplebookreader.app.common.habitOf
import com.irochi.simplebookreader.domain.reading.PageFit
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ViewMode

/**
 * The rows of one quick setting, the choice in effect ticked: the same in the menu over a book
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

/** The rows of a setting that is about how the book is laid out. */
@Composable
private fun LayoutRows(item: QuickItem, picking: Picking) {
    rowsOf(item, picking.of.layout, picking.of.comes).forEach { row ->
        MenuChoice(row.label, Chosen(row.checked, row.changed), row.enabled) { picking.pick(row.change) }
    }
}

/**
 * One row of a setting of the layout: what it is called, whether it is in effect, whether that is
 * otherwise than the layout comes, and what choosing it does.
 */
private class LayoutRow(
    val label: Int,
    val checked: Boolean,
    val changed: Boolean,
    val enabled: Boolean = true,
    val change: ViewChoices.() -> Unit,
)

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
    val another = kindOf(layout.mode) != kindOf(comes.mode)
    return listOf(
        R.string.view_single to ViewMode.SinglePage,
        R.string.view_spread to facing,
        R.string.view_sliding to ViewMode.SlidingSpread,
        R.string.view_continuous to ViewMode.Continuous,
    ).map { (label, mode) ->
        val mine = layout.mode == mode
        LayoutRow(label, checked = mine, changed = mine && another) { show(mode) }
    }
}

private fun kindOf(mode: ViewMode) = mode::class

/** Whether a page is first shown whole, or as wide as the screen. */
private fun fitRows(layout: ReadingLayout, comes: ReadingLayout): List<LayoutRow> =
    listOf(R.string.view_fit_page to PageFit.WHOLE_PAGE, R.string.view_fit_width to PageFit.WIDTH).map { (label, fit) ->
        val mine = layout.fit == fit
        LayoutRow(label, checked = mine, changed = mine && fit != comes.fit) { fit(fit) }
    }

/** Only facing pages have a cover that may stand alone: for any other layout the row is there but cannot be chosen. */
private fun coverRow(layout: ReadingLayout, comes: ReadingLayout): LayoutRow {
    val alone = coverAloneIn(layout)
    // Facing pages come with their cover alone, unless the layout they come as says otherwise.
    val changed = alone != null && alone != (coverAloneIn(comes) ?: true)
    return LayoutRow(R.string.view_cover_alone, checked = alone == true, changed, enabled = alone != null) {
        show(ViewMode.Spread(coverAlone = alone == false))
    }
}

private fun directionRow(layout: ReadingLayout, comes: ReadingLayout): LayoutRow {
    val leftward = layout.direction == PageTurnDirection.RIGHT_TO_LEFT
    val other = if (leftward) PageTurnDirection.LEFT_TO_RIGHT else PageTurnDirection.RIGHT_TO_LEFT
    val changed = layout.direction != comes.direction
    return LayoutRow(R.string.view_right_to_left, leftward, changed) { read(other) }
}

private fun marginsRow(layout: ReadingLayout, comes: ReadingLayout): LayoutRow {
    val cut = layout.cropMargins
    return LayoutRow(R.string.view_crop_margins, cut, changed = cut != comes.cropMargins) { cropMargins(!cut) }
}

/** Whether the cover stands alone, where pages face each other; null for any other layout. */
private fun coverAloneIn(layout: ReadingLayout): Boolean? = (layout.mode as? ViewMode.Spread)?.coverAlone
