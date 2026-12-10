package com.irochi.simplebookreader.app.common

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import kotlinx.coroutines.launch

/** The frame every open book shares: its title, a way back to the library, and the book's own options. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookScaffold(
    bar: BookBar,
    panel: @Composable (close: () -> Unit) -> Unit,
    options: @Composable RowScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val panel = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val closePanel: () -> Unit = { scope.launch { panel.close() } }
    // Back closes the side panel first, then the book.
    BackHandler(onBack = if (panel.isOpen) closePanel else bar.onClose)
    ModalNavigationDrawer(
        drawerState = panel,
        // Only an open panel answers swipes, so swiping from the edge still turns pages.
        gesturesEnabled = panel.isOpen,
        drawerContent = { ModalDrawerSheet { panel(closePanel) } },
    ) {
        Scaffold(
            topBar = { if (bar.shown) TopBar(bar, options) { scope.launch { panel.open() } } },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center, content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(bar: BookBar, options: @Composable RowScope.() -> Unit, onOpenPanel: () -> Unit) {
    TopAppBar(
        title = { Text(bar.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            IconButton(onClick = bar.onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.reader_back))
            }
        },
        actions = {
            if (bar.panel) PanelButton(onOpenPanel)
            if (bar.marked != null) BookmarkButton(bar.marked, bar.onToggleBookmark)
            options()
            ThemeMenu()
        },
    )
}

/**
 * What the top bar of an open book shows: its title, the way back, and the bookmark button.
 * [marked] says whether what is on screen is bookmarked; while it is null there is no button yet.
 * Without [panel] there is no button for the side panel either, as when the book is still shut.
 */
class BookBar(
    val title: String,
    val onClose: () -> Unit,
    val marked: Boolean?,
    val onToggleBookmark: () -> Unit,
    val panel: Boolean = true,
    /** False while the reader has put the bar away to see more of the page. */
    val shown: Boolean = true,
)

@Composable
private fun PanelButton(onOpen: () -> Unit) {
    IconButton(onClick = onOpen, modifier = Modifier.testTag(BookTags.CONTENTS)) {
        Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.book_contents))
    }
}

@Composable
private fun BookmarkButton(marked: Boolean, onToggle: () -> Unit) {
    val description = stringResource(if (marked) R.string.bookmark_remove else R.string.bookmark_add)
    IconButton(onClick = onToggle, modifier = Modifier.testTag(BookTags.BOOKMARK)) {
        // Filled and coloured when the place is bookmarked, an outline when it is not.
        Icon(
            imageVector = if (marked) Icons.Filled.Star else StarOutline,
            contentDescription = description,
            tint = if (marked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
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

/**
 * A bar along the bottom for moving quickly through a book that has no pages to count: the handle
 * stands at how far through the book the reader is. Dragging only moves the handle; the book goes
 * there when the finger lets go.
 */
@Composable
fun ProgressSlider(progress: Float, onGoTo: (Float) -> Unit) {
    val handle = remember(progress) { SliderState(progress.coerceIn(0f, 1f)) }
    val label = stringResource(R.string.book_progress_slider)
    Slider(
        state = handle,
        onValueChange = { handle.value = it },
        onValueChangeFinished = { onGoTo(handle.value.coerceIn(0f, 1f)) },
        modifier = Modifier
            .fillMaxWidth()
            .aboveSystemGestures()
            .height(SLIDER_HEIGHT.dp)
            .padding(horizontal = 16.dp)
            .semantics { contentDescription = label }
            .testTag(BookTags.PROGRESS_SLIDER),
    )
}

private const val SLIDER_HEIGHT = 36

/**
 * Lifts a bar that lies along the bottom of the screen out of the strip where the system itself
 * takes swipes. On a device steered by gestures a drag there switches apps or goes home instead
 * of moving the bar. Where the system draws buttons, their room is already left free and nothing
 * more is added.
 */
@Composable
fun Modifier.aboveSystemGestures(): Modifier {
    val strip = WindowInsets.mandatorySystemGestures.exclude(WindowInsets.navigationBars)
    return windowInsetsPadding(strip.only(WindowInsetsSides.Bottom))
}
