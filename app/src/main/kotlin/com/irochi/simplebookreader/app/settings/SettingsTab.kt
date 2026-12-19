package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.common.OnShow

/**
 * One tab of the settings that hold for all books: its name, and the choices under it. What they
 * do is seen at once on the book beside them, since the book being read is out of sight while the
 * settings are open. While the tab is open the book has [onShow] what the tab's choices are
 * about, where that is not in sight of itself.
 */
internal class SettingsTab(
    val label: Int,
    val name: String,
    val onShow: OnShow = OnShow(),
    val choices: @Composable ColumnScope.() -> Unit,
)
