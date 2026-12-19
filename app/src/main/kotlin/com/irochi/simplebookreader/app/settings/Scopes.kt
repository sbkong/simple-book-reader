package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.reader.BookBeingRead
import com.irochi.simplebookreader.app.reader.LayoutChoice
import com.irochi.simplebookreader.domain.library.Book

/** Whose the settings on screen are: the book's being read, or those that hold for all books. */
internal enum class Scope(val tag: String, val label: Int) {
    BOOK("book", R.string.scope_book),
    ALL("all", R.string.scope_all),
}

/**
 * The scopes the settings have, by where they were opened. From a paged book there are two, and
 * a screen of the settings shows one of them alone: what is the book's own, or what holds for
 * all books. Anywhere else there is only what holds for all books. [shown] is the layout offered
 * where the settings were opened, the book's own when there is a book; [forAll], the one for
 * books that have none.
 */
internal class Scopes(
    private val read: BookBeingRead?,
    private val shown: LayoutChoice?,
    private val forAll: LayoutChoice?,
) {
    /** Whether there is a book whose own settings are told apart from those for all books. */
    val both: Boolean get() = read != null && shown != null

    /** The book whose own settings the one scope is. */
    val book: Book? get() = read?.reading?.book

    /** The scope on screen where [asked] is asked for: without a book there is nothing of a book's own. */
    fun at(asked: Scope): Scope = if (both) asked else Scope.ALL

    /** The layout the settings show and change in [scope]: the book's own, or the one for all books. */
    fun layoutAt(scope: Scope): LayoutChoice? = if (both && scope == Scope.ALL) forAll else shown
}

/**
 * The switch between the two scopes, across the top of the settings: the one on screen is filled
 * in, so that it is plain at a glance whose settings these are.
 */
@Composable
internal fun ScopeSwitch(chosen: Scope, onChoose: (Scope) -> Unit) {
    val round = MaterialTheme.shapes.medium
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(round)
            .border(1.dp, MaterialTheme.colorScheme.outline, round)
            .selectableGroup(),
    ) { Scope.entries.forEach { scope -> Side(scope, chosen = scope == chosen) { onChoose(scope) } } }
}

/** One half of the switch. */
@Composable
private fun RowScope.Side(scope: Scope, chosen: Boolean, onChoose: () -> Unit) {
    val colours = MaterialTheme.colorScheme
    Box(
        Modifier
            .weight(1f)
            .height(SIDE.dp)
            .background(if (chosen) colours.primary else Color.Transparent)
            .selectable(selected = chosen, role = Role.Tab, onClick = onChoose)
            .testTag(BookTags.settingsScope(scope.tag)),
        contentAlignment = Alignment.Center,
    ) {
        val ink = if (chosen) colours.onPrimary else colours.onSurfaceVariant
        Text(stringResource(scope.label), color = ink, style = MaterialTheme.typography.titleSmall)
    }
}

private const val SIDE = 44
