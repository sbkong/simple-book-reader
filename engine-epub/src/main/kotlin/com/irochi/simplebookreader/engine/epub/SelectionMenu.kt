package com.irochi.simplebookreader.engine.epub

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import com.irochi.simplebookreader.domain.annotation.HighlightColor

/** What the reader can do with words they selected. */
internal enum class SelectionChoice(val label: Int) {
    HIGHLIGHT(R.string.epub_mark_highlight),
    NOTE(R.string.epub_mark_note),
    COPY(R.string.epub_mark_copy),
}

/**
 * The menu shown over selected words. It replaces the system's own menu, so copying is offered
 * here too.
 */
internal class SelectionMenu(private val onChoice: (SelectionChoice) -> Unit) : ActionMode.Callback {
    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        SelectionChoice.entries.forEach { menu.add(Menu.NONE, it.ordinal, it.ordinal, it.label) }
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        val choice = choiceFor(item.itemId) ?: return false
        onChoice(choice)
        mode.finish()
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) = Unit
}

/** The choice a menu item stands for; none for an item this menu did not add. */
internal fun choiceFor(itemId: Int): SelectionChoice? = SelectionChoice.entries.getOrNull(itemId)

internal fun copyToClipboard(context: Context, words: String) {
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    clipboard?.setPrimaryClip(ClipData.newPlainText(null, words))
}

/** The six shared colours as they are painted over text. */
internal val HighlightColor.tint: Int get() = TINTS.getValue(this)

private const val PINK = 0xFFF48FB1.toInt()
private const val ORANGE = 0xFFFFB74D.toInt()
private const val YELLOW = 0xFFFFEB3B.toInt()
private const val GREEN = 0xFFAED581.toInt()
private const val BLUE = 0xFF64B5F6.toInt()
private const val PURPLE = 0xFFBA68C8.toInt()
private val TINTS = mapOf(
    HighlightColor.PINK to PINK,
    HighlightColor.ORANGE to ORANGE,
    HighlightColor.YELLOW to YELLOW,
    HighlightColor.GREEN to GREEN,
    HighlightColor.BLUE to BLUE,
    HighlightColor.PURPLE to PURPLE,
)
