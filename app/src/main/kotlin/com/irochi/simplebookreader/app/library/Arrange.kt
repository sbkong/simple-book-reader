package com.irochi.simplebookreader.app.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.FloatMenu
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.domain.library.BookOrder
import com.irochi.simplebookreader.domain.library.ShelfLook

/** How the shelf is arranged just now, and the means of arranging it. */
internal class Arrange(val state: ArrangedState, val arranging: Arranging)

/** The buttons every library bar has for finding a book and for arranging the shelf. */
@Composable
internal fun ArrangeButtons(arrange: Arrange) {
    IconButton(onClick = arrange.arranging::search, modifier = Modifier.testTag(LibraryTags.SEARCH)) {
        Icon(LineIcons.Search, stringResource(R.string.library_search))
    }
    ArrangeMenu(arrange)
}

/** The order of the books and whether they are shown as covers or as lines; a tick marks each choice in effect. */
@Composable
private fun ArrangeMenu(arrange: Arrange) {
    var open by remember { mutableStateOf(false) }
    val now = arrange.state.arrangement
    // The menu is put beside its own button, and unfolds from it.
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag(LibraryTags.ARRANGE)) {
            Icon(LineIcons.More, stringResource(R.string.library_arrange))
        }
        FloatMenu(expanded = open, onDismissRequest = { open = false }) {
            ORDERS.forEach { (order, label) ->
                MenuChoice(label, checked = now.order == order) {
                    open = false
                    arrange.arranging.order(order)
                }
            }
            HorizontalDivider()
            LOOKS.forEach { (look, label) ->
                MenuChoice(label, checked = now.look == look) {
                    open = false
                    arrange.arranging.look(look)
                }
            }
        }
    }
}

/** Replaces the bar while the reader looks for a title: where to type it, and a way out. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SearchBar(arrange: Arrange) {
    val typing = remember { FocusRequester() }
    LaunchedEffect(Unit) { typing.requestFocus() }
    TopAppBar(
        title = {
            TextField(
                value = arrange.state.sought.orEmpty(),
                onValueChange = arrange.arranging::seek,
                modifier = Modifier.fillMaxWidth().focusRequester(typing).testTag(LibraryTags.SEARCH_FIELD),
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                ),
            )
        },
        navigationIcon = {
            IconButton(arrange.arranging::stopSearching, Modifier.testTag(LibraryTags.SEARCH_CLOSE)) {
                Icon(LineIcons.Close, stringResource(R.string.library_search_close))
            }
        },
    )
}

private val ORDERS = listOf(
    BookOrder.ADDED to R.string.order_added,
    BookOrder.READ to R.string.order_read,
    BookOrder.TITLE to R.string.order_title,
)

private val LOOKS = listOf(
    ShelfLook.GRID to R.string.look_grid,
    ShelfLook.LIST to R.string.look_list,
)
