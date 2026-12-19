package com.irochi.simplebookreader.app.common

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** A choice in a menu: a row as in the settings, on a filled ground while it is the one in effect. */
@Composable
fun MenuChoice(@StringRes label: Int, checked: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    ChoiceGround(checked, enabled = enabled, onClick = onClick) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
    }
}
