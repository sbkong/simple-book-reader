package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.LocalQuickChoice
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.QuickSettings

/**
 * The top-bar button and its menu of quick settings: the settings the reader chose to have at
 * hand over the book, each kind apart from the next, and under them what can be done with the
 * book itself. Until the reader chooses, the settings are those of how the book is laid out.
 * Without [deeds] the book is not a file of the reader's, and there is nothing to do with it.
 */
@Composable
fun ViewOptionsMenu(deeds: BookDeeds?) {
    var open by remember { mutableStateOf(false) }
    val close = { open = false }
    val menu = (LocalQuickChoice.current?.settings ?: QuickSettings()).menu
    IconButton(onClick = { open = true }, modifier = Modifier.testTag(ReaderTags.VIEW_OPTIONS)) {
        Icon(LineIcons.More, stringResource(R.string.reader_view_options))
    }
    DropdownMenu(expanded = open, onDismissRequest = close) {
        menu.forEachIndexed { position, kind ->
            if (position > 0) HorizontalDivider()
            Named(kind.first().kind)
            kind.forEach { QuickRows(it, close) }
        }
        if (deeds != null) DeedRows(deeds, parted = menu.isNotEmpty(), close)
    }
}

/** What can be done with the book itself, [parted] from the settings above when there are any. */
@Composable
private fun DeedRows(deeds: BookDeeds, parted: Boolean, close: () -> Unit) {
    if (parted) HorizontalDivider()
    val rows = listOf(R.string.page_edit to deeds.onEditPages, R.string.export_annotated to deeds.onExport)
    rows.forEach { (name, deed) ->
        MenuChoice(name) {
            close()
            deed()
        }
    }
}

/**
 * What a kind of setting is called, over its rows in the menu, where the rows do not say it
 * themselves: "dark" and "fade" are a look and a way of turning pages. In the settings each of
 * these has a tab that says so.
 */
@Composable
private fun Named(kind: QuickItem.Kind) {
    val name = NAMES[kind] ?: return
    Text(
        stringResource(name),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val NAMES = mapOf(QuickItem.Kind.LOOK to R.string.quick_theme, QuickItem.Kind.TURN to R.string.quick_turn)
