package com.irochi.simplebookreader.app.reader

import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.R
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
    rowsOf(item, picking.of.layout).forEach { row ->
        MenuChoice(row.label, row.checked, row.enabled) { picking.pick(row.change) }
    }
}

/** One row of a setting of the layout: what it is called, whether it is in effect, and what choosing it does. */
private class LayoutRow(
    val label: Int,
    val checked: Boolean,
    val enabled: Boolean = true,
    val change: ViewChoices.() -> Unit,
)

/** The rows of [item] for a book laid out as [layout] is; none for a setting that is not about the layout. */
private fun rowsOf(item: QuickItem, layout: ReadingLayout): List<LayoutRow> = when (item) {
    QuickItem.VIEW_MODE -> modeRows(layout)
    QuickItem.FIT -> fitRows(layout)
    QuickItem.COVER_ALONE -> listOf(coverRow(layout))
    QuickItem.RIGHT_TO_LEFT -> listOf(directionRow(layout))
    QuickItem.CROP_MARGINS -> listOf(marginsRow(layout))
    else -> emptyList()
}

/** How many pages are on screen, and whether they are turned or scrolled. Facing pages keep their cover as it is. */
private fun modeRows(layout: ReadingLayout): List<LayoutRow> {
    val facing = ViewMode.Spread(coverAloneIn(layout) ?: true)
    return listOf(
        R.string.view_single to ViewMode.SinglePage,
        R.string.view_spread to facing,
        R.string.view_sliding to ViewMode.SlidingSpread,
        R.string.view_continuous to ViewMode.Continuous,
    ).map { (label, mode) -> LayoutRow(label, checked = layout.mode == mode) { show(mode) } }
}

/** Whether a page is first shown whole, or as wide as the screen. */
private fun fitRows(layout: ReadingLayout): List<LayoutRow> =
    listOf(R.string.view_fit_page to PageFit.WHOLE_PAGE, R.string.view_fit_width to PageFit.WIDTH)
        .map { (label, fit) -> LayoutRow(label, checked = layout.fit == fit) { fit(fit) } }

/** Only facing pages have a cover that may stand alone: for any other layout the row is there but cannot be chosen. */
private fun coverRow(layout: ReadingLayout): LayoutRow {
    val alone = coverAloneIn(layout)
    return LayoutRow(R.string.view_cover_alone, checked = alone == true, enabled = alone != null) {
        show(ViewMode.Spread(coverAlone = alone == false))
    }
}

private fun directionRow(layout: ReadingLayout): LayoutRow {
    val leftward = layout.direction == PageTurnDirection.RIGHT_TO_LEFT
    val other = if (leftward) PageTurnDirection.LEFT_TO_RIGHT else PageTurnDirection.RIGHT_TO_LEFT
    return LayoutRow(R.string.view_right_to_left, checked = leftward) { read(other) }
}

private fun marginsRow(layout: ReadingLayout): LayoutRow =
    LayoutRow(R.string.view_crop_margins, checked = layout.cropMargins) { cropMargins(!layout.cropMargins) }

/** Whether the cover stands alone, where pages face each other; null for any other layout. */
private fun coverAloneIn(layout: ReadingLayout): Boolean? = (layout.mode as? ViewMode.Spread)?.coverAlone
