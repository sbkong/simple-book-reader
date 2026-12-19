package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.irochi.simplebookreader.app.common.LocalMarkingChanged
import com.irochi.simplebookreader.app.common.LocalOnShow
import com.irochi.simplebookreader.app.common.LocalPenChoice
import com.irochi.simplebookreader.app.common.LocalPlacesChoice
import com.irochi.simplebookreader.app.common.PenHabit
import com.irochi.simplebookreader.app.common.showingMoreToScroll
import com.irochi.simplebookreader.app.reader.LocalBookBeingRead
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.reading.PanelPlace
import com.irochi.simplebookreader.domain.reading.PanelPlaces

/**
 * The settings, on a screen of their own over whatever was open: a tab for each kind of setting,
 * and beside the choices a book, open in the reader itself, on which every choice is seen and
 * tried at once: the book being read, or the app's sample where none is. Every choice is kept at
 * once; going back shows the book or the library as it was left.
 */
@Composable
fun SettingsScreen(onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // The settings are a window of their own, so the pen is kept from going back here as in the app.
        val kept = PenHabit.KEPT_FROM_GOING_BACK in LocalPenChoice.current?.chosen.orEmpty()
        PenKeptFromGoingBack(kept) {
            Surface(Modifier.fillMaxSize().testTag(BookTags.SETTINGS_SCREEN)) {
                val beside = remember { Beside() }
                val tabs = settingsTabs(beside)
                var chosen by rememberSaveable { mutableIntStateOf(0) }
                val tabbed = Tabbed(tabs, chosen.coerceIn(tabs.indices)) {
                    chosen = it
                    beside.licences = false
                }
                val place = LocalPlacesChoice.current?.places?.settings ?: PanelPlaces.SETTINGS
                val shown = Shown(tabbed, beside, onClose)
                BoxWithConstraints { SettingsLaidOut(shown, laidOut(place, maxWidth, maxHeight)) }
            }
        }
    }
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

/** Everything the screen shows: the tabs, what stands beside them, and the way out. */
private class Shown(val tabbed: Tabbed, val beside: Beside, val onClose: () -> Unit)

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

/** The way back, what the settings are for, the tabs, and under them the choices of the tab that is shown. */
@Composable
private fun Choices(shown: Shown, modifier: Modifier) {
    val tabbed = shown.tabbed
    Column(modifier.testTag(BookTags.SETTINGS_CHOICES)) {
        Row(Modifier.height(TITLE.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(shown.onClose, Modifier.testTag(BookTags.SETTINGS_CLOSE)) {
                Icon(LineIcons.Back, stringResource(R.string.settings_back))
            }
            val large = MaterialTheme.typography.titleLarge
            Text(titleOfSettings(), style = large, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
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
        tabbed.shown.asItComes?.let { AsItComesRow(it) }
        val scrolled = Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
        // Where the choices are a book's own, what is not as books come is marked, so that the reader sees it.
        val marking = tabbed.shown.asItComes != null
        CompositionLocalProvider(LocalMarkingChanged provides marking) {
            Column(scrolled, content = tabbed.shown.choices)
        }
    }
}

/**
 * Under the tabs and apart from the choices, where those are a book's own: what has everything
 * under the tab as books come again. It can be touched only while something there was changed.
 */
@Composable
private fun AsItComesRow(comes: AsItComes) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
        TextButton(comes.onReset, Modifier.testTag(BookTags.SETTINGS_RESET), enabled = comes.changed) {
            Text(stringResource(R.string.settings_reset))
        }
    }
    HorizontalDivider()
}

/**
 * What the settings are for, said in their name: opened from a paged book, that book, whose own
 * what is chosen for its layout is; opened anywhere else, what holds until a book says otherwise.
 */
@Composable
private fun titleOfSettings(): String {
    val book = LocalBookBeingRead.current?.reading?.book?.title
    val forAll = stringResource(R.string.settings_title_default)
    return book?.let { stringResource(R.string.settings_title_book, it) } ?: forAll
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
                // The tab open says what of the book's surroundings is brought out to be seen.
                CompositionLocalProvider(LocalOnShow provides shown.tabbed.shown.onShow) {
                    SampleBook(shown.beside.turns, shown.onClose)
                }
            }
        }
    }
}

private const val WIDE = 700
private const val MOST = 0.7f
private const val BOOK_EDGE = 12
private const val TITLE = 56
