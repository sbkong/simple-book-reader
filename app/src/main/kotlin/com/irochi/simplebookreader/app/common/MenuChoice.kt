package com.irochi.simplebookreader.app.common

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.irochi.simplebookreader.app.R

/** A menu choice that shows a check mark while it is the one in effect. */
@Composable
fun MenuChoice(@StringRes label: Int, checked: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    MenuChoice(stringResource(label), Chosen(checked), enabled, onClick)

/** A choice that also says whether it is as it comes; see [Chosen]. */
@Composable
fun MenuChoice(@StringRes label: Int, chosen: Chosen, enabled: Boolean = true, onClick: () -> Unit) =
    MenuChoice(stringResource(label), chosen, enabled, onClick)

/**
 * How a choice stands: [ticked] when it is the one in effect, and [changed] when the reader has
 * it otherwise than it comes. A changed one is marked among the choices of the settings.
 */
class Chosen(val ticked: Boolean, val changed: Boolean = false)

/** A choice in a menu, ticked when it is the one chosen. */
@Composable
fun MenuChoice(label: String, chosen: Chosen, enabled: Boolean = true, onClick: () -> Unit) {
    // As proposed a menu's choice is the row of the settings: the chosen one on a filled ground.
    if (LocalProposedLook.current) {
        return ChoiceGround(chosen.ticked, enabled = enabled, onClick = onClick) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        modifier = Modifier.markedIf(chosen.changed),
        enabled = enabled,
        leadingIcon = { if (chosen.ticked) Icon(LineIcons.Check, contentDescription = null) },
    )
}

/**
 * Among the choices of the settings, marks what is not as it comes: a tint behind it, and for
 * tests and screen readers the word that says so.
 */
@Composable
fun Modifier.markedIf(changed: Boolean): Modifier {
    if (!changed || !LocalMarkingChanged.current) return this
    val said = stringResource(R.string.settings_changed)
    return background(MaterialTheme.colorScheme.secondaryContainer).semantics { stateDescription = said }
}
