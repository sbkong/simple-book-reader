package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import com.irochi.simplebookreader.app.common.OnShow

/**
 * One tab of the settings: its name, and the choices under it. What they do is seen at once on
 * the book beside them, since the book being read is out of sight while the settings are open.
 * [asItComes] says whether anything under the tab was changed and takes all of it back. Only a
 * tab whose choices are a book's own has one: what is chosen where no book is read is what books
 * come with, and has nothing to go back to. While the tab is open the book has [onShow] what the tab's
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
 * again: a book's own layout goes back to the one for all books.
 */
internal class AsItComes(val changed: Boolean, val onReset: () -> Unit)
