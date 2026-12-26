package com.irochi.simplebookreader.app.settings

import com.irochi.simplebookreader.app.common.appearing
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.irochi.simplebookreader.app.common.LocalOpenBooksChoice
import com.irochi.simplebookreader.app.common.LocalOpenBooksSample
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.irochi.simplebookreader.app.PenKeptFromGoingBack
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.Licenses
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.LocalOnShow
import com.irochi.simplebookreader.app.common.OnShow
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.LocalPlacesChoice
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.common.Tokens
import com.irochi.simplebookreader.app.common.showingMoreToScroll
import com.irochi.simplebookreader.app.reader.LocalBookBeingRead
import com.irochi.simplebookreader.app.reader.LocalLayoutChoice
import com.irochi.simplebookreader.app.reader.LocalLayoutForAll
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.reading.PanelPlace
import com.irochi.simplebookreader.domain.reading.PanelPlaces

/**
 * The settings, on a screen of their own over whatever was open, and beside the choices a book,
 * open in the reader itself, on which every choice is seen and tried at once: the book being
 * read, or the app's sample where none is. Opened from a paged book they are in two, and show one
 * at a time: what is that book's own, and what holds for all books, a tab for each kind of
 * setting. Anywhere else there is only what holds for all books. Every choice is kept at once;
 * going back shows the book or the library as it was left.
 */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // The settings are a window of their own, so the pen is kept from going back here as in the app.
        val kept = PenHabit.KEPT_FROM_GOING_BACK in LocalPenChoice.current?.chosen.orEmpty()
        PenKeptFromGoingBack(kept) {
            Surface(Modifier.fillMaxSize().appearing().testTag(BookTags.SETTINGS_SCREEN)) {
                val scopes = Scopes(LocalBookBeingRead.current, LocalLayoutChoice.current, LocalLayoutForAll.current)
                // Opened from a book, the settings begin with what is the book's own.
                var asked by rememberSaveable { mutableStateOf(Scope.BOOK) }
                val scope = scopes.at(asked)
                // The choices and the book beside them have the layout of the scope on screen.
                CompositionLocalProvider(LocalLayoutChoice provides scopes.layoutAt(scope)) {
                    SettingsOf(Scoped(scopes, scope) { asked = it }, onClose)
                }
            }
        }
    }
}

/** The scopes there are, the one on screen, and how the other is brought on. */
internal class Scoped(val scopes: Scopes, val scope: Scope, val onChoose: (Scope) -> Unit) {
    /** The book whose own settings are on screen; null while those for all books are. */
    val book: Book? get() = scopes.book.takeIf { scope == Scope.BOOK }
}

/** The settings of the scope on screen, standing where the reader put them. */
@Composable
private fun SettingsOf(scoped: Scoped, onClose: () -> Unit) {
    val beside = remember { Beside() }
    val tabs = settingsTabs(beside)
    var chosen by rememberSaveable { mutableIntStateOf(0) }
    val tabbed = Tabbed(tabs, chosen.coerceIn(tabs.indices)) {
        chosen = it
        beside.licences = false
    }
    // Whatever was read where the book stands is left when the other scope is brought on.
    val scopedAnew = Scoped(scoped.scopes, scoped.scope) {
        beside.licences = false
        scoped.onChoose(it)
    }
    val place = LocalPlacesChoice.current?.places?.settings ?: PanelPlaces.SETTINGS
    val shown = Shown(OnScreen(scopedAnew, tabbed), beside, onClose)
    BoxWithConstraints { SettingsLaidOut(shown, laidOut(place, maxWidth, maxHeight)) }
}

/** What the choices ask of what stands beside them. */
internal class Beside {
    /** Goes up when a choice is best seen by a page turning: the book shown then turns one. */
    var turns by mutableIntStateOf(0)

    /** The licences are read where the book stands, until they are left. */
    var licences by mutableStateOf(false)
}

/** The tabs, the one shown, and how another is chosen. */
private class Tabbed(val tabs: List<SettingsTab>, val at: Int, val onChoose: (Int) -> Unit) {
    val shown: SettingsTab get() = tabs[at]
}

/** What is chosen of the settings to be on screen: the scope, and under the one for all books the tab. */
private class OnScreen(val scoped: Scoped, val tabbed: Tabbed) {
    /** What the book beside the choices has brought out: what the open tab is about, where there are tabs. */
    val onShow: OnShow get() = if (scoped.book == null) tabbed.shown.onShow else OnShow()
}

/** Everything the screen shows: the choices, what stands beside them, and the way out. */
private class Shown(val chosen: OnScreen, val beside: Beside, val onClose: () -> Unit)

/**
 * How the choices and the book stand on the screen: side by side or one over the other, which of
 * them comes first, and how much the choices take; half of the room where [size] is null.
 */
internal class Laid(val sideBySide: Boolean, val choicesFirst: Boolean, val size: Dp?)

/**
 * The choices stand where the reader put them, as large as they chose and never nearly all of the
 * room. Where the screen is too narrow for the two side by side, a side chosen to the left or the
 * right gives way: the book stands over the choices, each with half of the room.
 */
internal fun laidOut(place: PanelPlace, wide: Dp, tall: Dp): Laid {
    val first = place.side == BoxSide.LEFT || place.side == BoxSide.TOP
    val upright = place.side.upright
    return when {
        upright && wide >= WIDE.dp -> Laid(sideBySide = true, first, minOf(place.size.dp, wide * MOST))
        upright -> Laid(sideBySide = false, choicesFirst = false, size = null)
        else -> Laid(sideBySide = false, first, minOf(place.size.dp, tall * MOST))
    }
}

/**
 * The choices and the book as they are [laid] out. Each is the same piece of screen wherever it
 * stands, so moving the choices to another side opens nothing anew.
 */
@Composable
private fun SettingsLaidOut(shown: Shown, laid: Laid) {
    val choices = remember { movableContentOf<Shown, Modifier> { now, room -> Choices(now, room) } }
    val book = remember { movableContentOf<Shown, Modifier> { now, room -> BesideTheChoices(now, room) } }
    val parts = Parts(shown, laid, choices, book)
    if (laid.sideBySide) Row { parts.InARow(this) } else Column { parts.InAColumn(this) }
}

/** The two parts of the screen, to be put side by side or one over the other. */
private class Parts(
    private val shown: Shown,
    private val laid: Laid,
    private val choices: @Composable (Shown, Modifier) -> Unit,
    private val book: @Composable (Shown, Modifier) -> Unit,
) {
    @Composable
    fun InARow(row: RowScope) = with(row) {
        val taken = Modifier.fillMaxHeight().then(laid.size?.let { Modifier.width(it) } ?: Modifier.weight(1f))
        InOrder(taken, Modifier.weight(1f).fillMaxHeight())
    }

    @Composable
    fun InAColumn(column: ColumnScope) = with(column) {
        val taken = Modifier.fillMaxWidth().then(laid.size?.let { Modifier.height(it) } ?: Modifier.weight(1f))
        InOrder(taken, Modifier.weight(1f).fillMaxWidth())
    }

    @Composable
    private fun InOrder(forChoices: Modifier, forBook: Modifier) {
        if (laid.choicesFirst) choices(shown, forChoices)
        book(shown, forBook)
        if (!laid.choicesFirst) choices(shown, forChoices)
    }
}

/**
 * The way back and what these are, the switch between the scopes where there are two, and under
 * that the choices of the scope on screen: a book's own, or the tabs of those for all books.
 */
@Composable
private fun Choices(shown: Shown, modifier: Modifier) {
    val scoped = shown.chosen.scoped
    Column(modifier.testTag(BookTags.SETTINGS_CHOICES)) {
        Row(Modifier.height(TITLE.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(shown.onClose, Modifier.testTag(BookTags.SETTINGS_CLOSE)) {
                Icon(LineIcons.Back, stringResource(R.string.settings_back))
            }
            val large = MaterialTheme.typography.titleLarge
            Text(stringResource(titleOf(scoped.scopes)), style = large, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (scoped.scopes.both) ScopeSwitch(scoped.scope, scoped.onChoose)
        val book = scoped.book
        if (book != null) BookChoices(book) else TabbedChoices(shown.chosen.tabbed)
    }
}

/**
 * What the settings are called. Opened where no book is read they are what books come with, and
 * say so; opened from a book they are only the settings, the switch under the name saying whose.
 */
internal fun titleOf(scopes: Scopes): Int = if (scopes.both) R.string.theme_menu else R.string.settings_title_default

/** The tabs of the settings for all books, and under them the choices of the tab that is shown. */
@Composable
private fun TabbedChoices(tabbed: Tabbed) {
    val scroll = rememberScrollState()
    // No tab is made wider than its name needs; where they still do not all fit, the row shows there are more.
    PrimaryScrollableTabRow(
        selectedTabIndex = tabbed.at,
        modifier = Modifier.showingMoreToScroll(scroll).testTag(BookTags.SETTINGS_TABS),
        scrollState = scroll,
        edgePadding = 4.dp,
        minTabWidth = 0.dp,
    ) {
        tabbed.tabs.forEachIndexed { position, tab ->
            Tab(
                selected = position == tabbed.at,
                onClick = { tabbed.onChoose(position) },
                text = { Text(stringResource(tab.label)) },
                modifier = Modifier.testTag(BookTags.settingsTab(tab.name)),
            )
        }
    }
    // The line under the tabs keeps from the first row as any line keeps from a row.
    val rows = Modifier.verticalScroll(rememberScrollState()).padding(top = Tokens.LINE_GAP.dp, bottom = 8.dp)
    Column(rows, content = tabbed.shown.choices)
}

/**
 * What stands beside the choices, on a ground a little apart from them: the book the choices are
 * seen on, or the licences while those are read.
 */
@Composable
private fun BesideTheChoices(shown: Shown, modifier: Modifier) {
    Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainer) {
        Surface(Modifier.fillMaxSize().padding(BOOK_EDGE.dp), shape = MaterialTheme.shapes.medium) {
            if (shown.beside.licences) {
                Licenses { shown.beside.licences = false }
            } else {
                Column {
                    RowOverTheSample()
                    // The tab open says what of the book's surroundings is brought out to be seen.
                    CompositionLocalProvider(LocalOnShow provides shown.chosen.onShow) {
                        SampleBook(shown.beside.turns, shown.onClose)
                    }
                }
            }
        }
    }
}

/**
 * The row of open books over the book the choices are seen on, while the reader has the row
 * shown: putting it away or bringing it back is seen there. It is to be looked at, not touched:
 * a book chosen in it would be opened under the settings.
 */
@Composable
private fun RowOverTheSample() {
    val row = LocalOpenBooksSample.current ?: return
    if (LocalOpenBooksChoice.current?.shown == false) return
    val untouched = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
    // The row leaves room for the device's own bar at the top of the screen; here it is not at the top.
    Box(untouched.consumeWindowInsets(WindowInsets.statusBars)) { row() }
}

private const val WIDE = 700
private const val MOST = 0.7f
private const val BOOK_EDGE = 12
private const val TITLE = 56
