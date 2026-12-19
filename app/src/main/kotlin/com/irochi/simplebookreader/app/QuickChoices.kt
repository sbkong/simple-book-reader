package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.irochi.simplebookreader.app.common.LocalPlacesChoice
import com.irochi.simplebookreader.app.common.LocalQuickChoice
import com.irochi.simplebookreader.app.common.PlacesChoice
import com.irochi.simplebookreader.app.common.QuickChoice
import com.irochi.simplebookreader.app.reader.LayoutChoice
import com.irochi.simplebookreader.app.reader.LocalLayoutChoice
import com.irochi.simplebookreader.app.reader.LocalLayoutForAll
import com.irochi.simplebookreader.app.reader.ViewChoices
import com.irochi.simplebookreader.app.settings.LocalBookCovers
import com.irochi.simplebookreader.app.settings.LocalRestingHand
import com.irochi.simplebookreader.domain.reading.LayoutDefault
import com.irochi.simplebookreader.domain.reading.PanelPlaces
import com.irochi.simplebookreader.domain.reading.PanelPlacesKept
import com.irochi.simplebookreader.domain.reading.QuickSettings
import com.irochi.simplebookreader.domain.reading.QuickSettingsKept
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.ScreenShape
import com.irochi.simplebookreader.domain.reading.ViewMode
import kotlinx.coroutines.launch

/**
 * Everything the settings choose that is kept with the library, offered to all of [content]: the
 * menu of quick settings, where the panels stand, and the layout for books that have none of
 * their own. The book the settings show tells a resting hand as the app's books do.
 */
@Composable
internal fun WithKeptChoices(container: AppContainer, content: @Composable () -> Unit) {
    val storage = container.storage
    WithQuickChoice(storage.quick) {
        WithPanelPlaces(storage.panelPlaces) {
            WithLayoutDefault(storage.layoutDefault, ReadingLayout.startingOn(screenShape())) {
                CompositionLocalProvider(
                    LocalRestingHand provides container.restingHand,
                    LocalBookCovers provides container.covers,
                    content = content,
                )
            }
        }
    }
}

/** The size of the app's window, as the layout of a book is chosen by it. */
@Composable
internal fun screenShape(): ScreenShape {
    val window = LocalWindowInfo.current.containerSize
    return with(LocalDensity.current) {
        ScreenShape(window.width.toDp().value.toInt(), window.height.toDp().value.toInt())
    }
}

/**
 * Lets everything in [content] show the menu of quick settings as the reader made it, and change
 * it as the app's settings do. The menu is as it comes for the moment it takes to read the choice.
 */
@Composable
internal fun WithQuickChoice(kept: QuickSettingsKept, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val now by remember(kept) { kept.quick() }.collectAsState(initial = null)
    val choice = quickChoiceOf(now) { scope.launch { kept.save(it) } }
    CompositionLocalProvider(LocalQuickChoice provides choice, content = content)
}

/** The menu as it stands [now], with what changes it: each change is the whole menu, which [keep] keeps. */
private fun quickChoiceOf(now: QuickSettings?, keep: (QuickSettings) -> Unit): QuickChoice? = now?.let { menu ->
    QuickChoice(menu) { item, taken -> keep(menu.with(item, taken)) }
}

/**
 * Lets everything in [content] stand its panels where the reader put them, and put them elsewhere
 * as the app's settings do. They stand as they come for the moment it takes to read the choice.
 */
@Composable
internal fun WithPanelPlaces(kept: PanelPlacesKept, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val read by remember(kept) { kept.places() }.collectAsState(initial = null)
    val held = remember(kept) { PlacesHeld { scope.launch { kept.save(it) } } }
    CompositionLocalProvider(LocalPlacesChoice provides held.choice(read), content = content)
}

/**
 * Where the panels stand as the reader last put them here: what is chosen holds at once, so that
 * a panel follows the slider that sizes it, and [keep] writes it down behind.
 */
private class PlacesHeld(private val keep: (PanelPlaces) -> Unit) {
    private var chosen by mutableStateOf<PanelPlaces?>(null)

    /** The places as they stand, with what places the panels otherwise; none until what was [read] is known. */
    fun choice(read: PanelPlaces?): PlacesChoice? = (chosen ?: read)?.let { places ->
        PlacesChoice(places) {
            chosen = it
            keep(it)
        }
    }
}

/**
 * Lets the settings, wherever no paged book is on screen, show and change the layout for books
 * that have none of their own: until the reader chooses one it is [starting], what this screen
 * would lay a book out as. A book on screen offers its own layout instead.
 */
@Composable
internal fun WithLayoutDefault(kept: LayoutDefault, starting: ReadingLayout, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val chosen by remember(kept) { kept.layout() }.collectAsState(initial = null)
    val now = chosen ?: starting
    val choices = remember(kept, now) { ForAllBooks(now) { scope.launch { kept.save(it) } } }
    // The layout for all books comes as this screen would lay a book out.
    val forAll = LayoutChoice(now, choices, starting)
    CompositionLocalProvider(LocalLayoutChoice provides forAll, LocalLayoutForAll provides forAll, content = content)
}

/** Changing the layout for all books: each change is kept at once. */
private class ForAllBooks(private val now: ReadingLayout, private val keep: (ReadingLayout) -> Unit) : ViewChoices {
    override fun show(mode: ViewMode) = arrange { it.copy(mode = mode) }

    override fun arrange(change: (ReadingLayout) -> ReadingLayout) {
        val changed = change(now)
        if (changed != now) keep(changed)
    }

    /** In one change, where the two that a book makes of it would each start from the layout as it was. */
    override fun lookLike(other: ReadingLayout) = arrange {
        it.copy(mode = other.mode, direction = other.direction, cropMargins = other.cropMargins, fit = other.fit)
    }
}
