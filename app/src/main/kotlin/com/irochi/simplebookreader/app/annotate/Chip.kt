package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** One of several ways a tool can work. */
internal class Chip(val name: Int, val tag: String, val chosen: Boolean, val onChoose: () -> Unit)

@Composable
internal fun Chips(chips: List<Chip>) {
    Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { chip ->
            FilterChip(chip.chosen, chip.onChoose, { Text(stringResource(chip.name)) }, Modifier.testTag(chip.tag))
        }
    }
}

/** Something that is on or off. */
@Composable
internal fun Choice(name: Int, tag: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(name), Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked = on, onCheckedChange = null)
    }
}

/** Something done at once. */
@Composable
internal fun Deed(name: Int, tag: String, onDo: () -> Unit) {
    TextButton(onDo, Modifier.padding(horizontal = 8.dp).testTag(tag)) { Text(stringResource(name)) }
}
