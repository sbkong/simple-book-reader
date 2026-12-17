package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable

/**
 * One tab of the settings: its name, and the choices under it. What they do is seen at once on
 * the sample book beside them, since the book being read is out of sight while the settings are open.
 */
internal class SettingsTab(
    val label: Int,
    val name: String,
    val choices: @Composable ColumnScope.() -> Unit,
)
