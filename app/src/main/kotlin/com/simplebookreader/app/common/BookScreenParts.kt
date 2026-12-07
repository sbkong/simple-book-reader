package com.simplebookreader.app.common

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simplebookreader.app.R
import kotlinx.coroutines.launch

/** The frame every open book shares: its title, a way back to the library, and the book's own options. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookScaffold(
    title: String,
    onClose: () -> Unit,
    contents: @Composable (close: () -> Unit) -> Unit,
    options: @Composable RowScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val panel = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val closePanel: () -> Unit = { scope.launch { panel.close() } }
    // Back closes the contents panel first, then the book.
    BackHandler(onBack = if (panel.isOpen) closePanel else onClose)
    ModalNavigationDrawer(
        drawerState = panel,
        // Only an open panel answers swipes, so swiping from the edge still turns pages.
        gesturesEnabled = panel.isOpen,
        drawerContent = { ModalDrawerSheet { contents(closePanel) } },
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.reader_back))
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { scope.launch { panel.open() } },
                            modifier = Modifier.testTag(BookTags.CONTENTS),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.book_contents))
                        }
                        options()
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center, content = content)
        }
    }
}

/** The small label at the bottom of an open book that says where the reader is. */
@Composable
fun BoxScope.PlaceLabel(text: String, tag: String) {
    Surface(
        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
        shape = MaterialTheme.shapes.small,
        tonalElevation = 4.dp,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp).testTag(tag),
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** A menu choice that shows a check mark while it is the one in effect. */
@Composable
fun MenuChoice(@StringRes label: Int, checked: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = { if (checked) Icon(Icons.Filled.Check, contentDescription = null) },
    )
}
