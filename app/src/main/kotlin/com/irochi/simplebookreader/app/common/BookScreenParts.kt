package com.irochi.simplebookreader.app.common

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import kotlinx.coroutines.launch

/** The frame every open book shares: a way back to the library, and the book's own options. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookScaffold(
    bar: BookBar,
    panel: @Composable (close: () -> Unit) -> Unit,
    options: @Composable RowScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val side = remember { SidePanel() }
    val closePanel: () -> Unit = { scope.launch { drawer.close() } }
    // Back closes the side panel first, then the book.
    BackHandler(onBack = if (drawer.isOpen) closePanel else bar.onClose)
    ModalNavigationDrawer(
        drawerState = drawer,
        // Only an open panel answers swipes, so swiping from the edge still turns pages.
        gesturesEnabled = drawer.isOpen,
        // The panel begins under whatever floats along the top, the row of open books for one: its
        // own tabs must not lie behind it.
        drawerContent = {
            ModalDrawerSheet(Modifier.padding(top = LocalFloatTop.current)) {
                val pinning = Pinning(false, onPin = { side.pin(closePanel) }, onClose = closePanel)
                // While the panel is pinned beside the book, this one, out of sight, holds nothing.
                if (!side.pinned) PanelWithPin(pinning) { panel(closePanel) }
            }
        },
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
                // Pinned, the panel stands beside the book and stays: choosing a place in it or
                // touching the book does not put it away, and put away it comes back pinned.
                if (side.beside) PinnedPanel(Pinning(true, onPin = side::unpin, onClose = side::shut)) { panel {} }
                BookUnderItsButtons(bar, options, content) { side.asked { scope.launch { drawer.open() } } }
            }
        }
    }
}

/**
 * The book with its buttons floating over it. Its buttons never move or resize what is being
 * read, whether they are shown or put away; only a panel pinned beside it takes room from it.
 */
@Composable
private fun RowScope.BookUnderItsButtons(
    bar: BookBar,
    options: @Composable RowScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
    onPanel: () -> Unit,
) {
    Box(Modifier.weight(1f).fillMaxHeight()) {
        val clear = LocalFloatTop.current + if (bar.shown) FLOATING_ROW.dp else 0.dp
        val gap = remember { TopGap() }
        CompositionLocalProvider(LocalClearTop provides clear, LocalTopGap provides gap) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center, content = content)
        }
        if (bar.shown) TopBar(bar, gap, options, onPanel)
    }
}

/**
 * The buttons at the top of an open book, floating over the page: the way back on the left, and
 * on the right the side panel, the bookmark, the book's own options and the look.
 */
@Composable
private fun BoxScope.TopBar(
    bar: BookBar,
    gap: TopGap,
    options: @Composable RowScope.() -> Unit,
    onOpenPanel: () -> Unit,
) {
    val room = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(top = LocalFloatTop.current)
    DisposableEffect(gap) { onDispose { gap.away() } }
    Row(room.then(gap.ofRow()).padding(horizontal = 8.dp, vertical = FLOAT_EDGE.dp).testTag(BookTags.TOP_BAR)) {
        FloatingButtons(gap.ofBack()) {
            IconButton(onClick = bar.onClose) {
                Icon(LineIcons.Back, stringResource(R.string.reader_back))
            }
        }
        Box(Modifier.weight(1f))
        FloatingButtons(gap.ofButtons()) {
            if (bar.panel) PanelButton(onOpenPanel)
            if (bar.marked != null) BookmarkButton(bar.marked, bar.onToggleBookmark)
            options()
            ThemeMenu()
        }
    }
}

/**
 * What the top of an open book shows: the way back and the bookmark button. The book's name is
 * not there: the row of open books says it.
 * [marked] says whether what is on screen is bookmarked; while it is null there is no button yet.
 * Without [panel] there is no button for the side panel either, as when the book is still shut.
 */
class BookBar(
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
        Icon(LineIcons.Contents, stringResource(R.string.book_contents))
    }
}

@Composable
private fun BookmarkButton(marked: Boolean, onToggle: () -> Unit) {
    val description = stringResource(if (marked) R.string.bookmark_remove else R.string.bookmark_add)
    IconButton(onClick = onToggle, modifier = Modifier.testTag(BookTags.BOOKMARK)) {
        // Filled and coloured when the place is bookmarked, an outline when it is not.
        Icon(
            imageVector = if (marked) LineIcons.StarMarked else LineIcons.Star,
            contentDescription = description,
            tint = if (marked) MaterialTheme.colorScheme.primary else LocalContentColor.current,
        )
    }
}

/** A menu choice that shows a check mark while it is the one in effect. */
@Composable
fun MenuChoice(@StringRes label: Int, checked: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) =
    MenuChoice(stringResource(label), checked, enabled, onClick)

/** A choice in a menu, ticked when it is the one chosen. */
@Composable
fun MenuChoice(label: String, checked: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = { if (checked) Icon(LineIcons.Check, contentDescription = null) },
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
            .height(FLOATING_BAR)
            .padding(horizontal = 16.dp)
            .semantics { contentDescription = label }
            .testTag(BookTags.PROGRESS_SLIDER),
        thumb = { FloatingHandle() },
        track = { FloatingLine() },
    )
}

private const val FLOAT_EDGE = 6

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
