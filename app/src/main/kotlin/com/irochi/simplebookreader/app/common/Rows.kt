package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R

/**
 * One of several things of which one is chosen. The chosen one lies on a filled ground. Where
 * another than the one things come with is chosen, the row they [comes] with says so at its end:
 * it is then plain that something was changed, and what to choose to have it back.
 */
@Composable
fun ChoiceRow(label: String, chosen: Boolean, comes: Boolean = false, onClick: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Tokens.GROUND_EDGE.dp)
            .clip(RoundedCornerShape(Tokens.ROW_ROUND.dp))
            .background(if (chosen) colours.secondaryContainer else Color.Transparent)
            .selectable(chosen, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = Tokens.ROW.dp)
            .padding(horizontal = (Tokens.EDGE - Tokens.GROUND_EDGE).dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (chosen) colours.onSecondaryContainer else colours.onSurface
        Text(label, Modifier.weight(1f), color = ink, style = MaterialTheme.typography.bodyLarge)
        if (comes) ComesSo(R.string.row_default)
    }
}

/** The small words at the end of a row that say how things come. */
@Composable
private fun ComesSo(words: Int) {
    val colours = MaterialTheme.colorScheme
    Text(
        stringResource(words),
        Modifier.border(1.dp, colours.outlineVariant, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp),
        color = colours.onSurfaceVariant,
        style = MaterialTheme.typography.labelSmall,
    )
}

/**
 * Something that is on or off, with a switch at its end. Where it is not as it [comes], on or
 * off, the words before the switch say how it comes; null where nothing is said of that.
 */
@Composable
fun SwitchRow(label: String, on: Boolean, comes: Boolean? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = Tokens.ROW.dp)
            .padding(horizontal = Tokens.EDGE.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge)
        if (comes != null && comes != on) ComesSo(if (comes) R.string.row_default_on else R.string.row_default_off)
        Switch(checked = on, onCheckedChange = null, modifier = Modifier.padding(start = 12.dp))
    }
}

/** What the rows under it are about. */
@Composable
fun GroupHeading(label: String) {
    Text(
        label,
        Modifier.padding(start = Tokens.EDGE.dp, end = Tokens.EDGE.dp, top = 12.dp, bottom = 4.dp),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

/** A line that says what the rows by it do. */
@Composable
fun RowNote(words: String) {
    Text(
        words,
        Modifier.padding(horizontal = Tokens.EDGE.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
}
