package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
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
    ChoiceGround(chosen, onClick = onClick) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (comes) ComesSo(R.string.row_default)
    }
}

/**
 * The ground of a row that is chosen by touching it: filled in where it is the one [chosen], and
 * what is written on it in the colour that goes with that. The row holds whatever [content] is
 * put on it: a name, and before or after it a picture or a button.
 */
@Composable
fun ChoiceGround(
    chosen: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
    content: @Composable RowScope.() -> Unit,
) {
    val colours = MaterialTheme.colorScheme
    val ink = if (chosen) colours.onSecondaryContainer else colours.onSurface
    Row(
        modifier
            .fillMaxWidth()
            .rowGround(if (chosen) colours.secondaryContainer else Color.Transparent)
            .selectable(chosen, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .rowWithin(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val written = if (enabled) ink else ink.copy(alpha = FAINT)
        CompositionLocalProvider(LocalContentColor provides written) { content() }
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
 * How something that is on or off stands: whether it is [on], how it [comes] where that is to
 * be said, and whether it can be changed at all just now.
 */
class Switched(val on: Boolean, val comes: Boolean? = null, val enabled: Boolean = true) {
    /** The words that say how it comes, where it is not so; null where it is, or nothing is said of it. */
    val comesSaid: Int?
        get() = when {
            comes == null || comes == on || !enabled -> null
            comes -> R.string.row_default_on
            else -> R.string.row_default_off
        }

    /** The same switch, saying how it comes only where that is [told]. */
    fun telling(told: Boolean): Switched = if (told) this else Switched(on, comes = null, enabled)
}

/** Something that is on or off, as plain as that. */
@Composable
fun SwitchRow(label: String, on: Boolean, onChange: (Boolean) -> Unit) =
    SwitchRow(label, Switched(on), onChange = onChange)

/**
 * Something that is on or off, with a switch at its end. Where it is not as it comes, the words
 * before the switch say how it comes. One that cannot be changed is faint and is not touched.
 */
@Composable
fun SwitchRow(label: String, switched: Switched, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    val colours = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .rowGround()
            .toggleable(switched.on, enabled = switched.enabled, role = Role.Switch, onValueChange = onChange)
            .rowWithin(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = if (switched.enabled) colours.onSurface else colours.onSurface.copy(alpha = FAINT)
        Text(label, Modifier.weight(1f).padding(end = 12.dp), color = ink, style = MaterialTheme.typography.bodyLarge)
        switched.comesSaid?.let { ComesSo(it) }
        RowSwitch(switched, Modifier.padding(start = 12.dp))
    }
}

/**
 * The switch at the end of a row: the theme's own, shown smaller. At its own size it is taller
 * than the words beside it and outweighs them; the row is what is touched, not the switch.
 */
@Composable
private fun RowSwitch(switched: Switched, modifier: Modifier = Modifier) {
    val room = modifier.size(Tokens.SWITCH_WIDE.dp, Tokens.SWITCH_TALL.dp)
    Box(room.testTag(BookTags.ROW_SWITCH), contentAlignment = Alignment.Center) {
        val own = Modifier.requiredSize(SWITCH_AS_IT_COMES_WIDE.dp, SWITCH_AS_IT_COMES_TALL.dp)
        val smaller = Tokens.SWITCH_TALL.toFloat() / SWITCH_AS_IT_COMES_TALL
        Switch(switched.on, onCheckedChange = null, own.scale(smaller), enabled = switched.enabled)
    }
}

/**
 * Something done at once by touching the row: its name across the middle of the same ground
 * every row has, in the colour of what can be done.
 */
@Composable
fun DeedRow(label: String, modifier: Modifier = Modifier, onDo: () -> Unit) {
    Row(
        modifier.fillMaxWidth().rowGround().clickable(role = Role.Button, onClick = onDo).rowWithin(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) { Text(label, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) }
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

/** How faint what cannot be chosen is written, as the theme has it for anything disabled. */
private const val FAINT = 0.38f

/** The size the theme's switch comes in. */
private const val SWITCH_AS_IT_COMES_WIDE = 52
private const val SWITCH_AS_IT_COMES_TALL = 32
