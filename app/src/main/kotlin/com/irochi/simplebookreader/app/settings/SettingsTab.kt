package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.OnShow

/**
 * One tab of the settings: its name, and the choices under it. What they do is seen at once on
 * the book beside them, since the book being read is out of sight while the settings are open.
 * [asItComes] says whether anything under the tab was changed and takes all of it back; a tab
 * with nothing to change has none. While the tab is open the book has [onShow] what the tab's
 * choices are about, where that is not in sight of itself.
 */
internal class SettingsTab(
    val label: Int,
    val name: String,
    val asItComes: AsItComes? = null,
    val onShow: OnShow = OnShow(),
    val choices: @Composable ColumnScope.() -> Unit,
)

/**
 * Whether the choices of a tab were [changed] from how they come, and what has them as they come
 * again. That is called by what they go back to: as the app first had them, said as resetting the
 * tab, unless the [label] says otherwise, as a book's layout goes back to the one for all books.
 */
internal class AsItComes(val changed: Boolean, val label: Int = R.string.settings_reset_tab, val onReset: () -> Unit)
