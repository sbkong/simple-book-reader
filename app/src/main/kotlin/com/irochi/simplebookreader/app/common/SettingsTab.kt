package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable

/**
 * One tab of the settings: its name, the choices under it, and a sample that shows at once what
 * those choices do, since the book itself is out of sight while the settings are open.
 */
internal class SettingsTab(
    val label: Int,
    val name: String,
    val choices: @Composable ColumnScope.() -> Unit,
    val sample: @Composable BoxScope.() -> Unit,
)
