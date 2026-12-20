package com.irochi.simplebookreader.engine.epub

import android.os.Handler
import android.os.Looper
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing
import com.irochi.simplebookreader.domain.reading.OpenPages
import com.irochi.simplebookreader.domain.reading.PageAsk
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.Side
import java.io.Closeable
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow.DROP_OLDEST
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.json.JSONException
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.ReadingProgression
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.locateProgression

/**
 * One EPUB open for reading. [show] puts its pages into a container on screen; the reader turns
 * pages by swiping or tapping the edges. Close it when done.
 */
class EpubReading internal constructor(
    private val publication: Publication,
    start: EpubLocation?,
) : Closeable {
    private val navigator = MutableStateFlow<EpubNavigatorFragment?>(null)

    /** The book's contents and search, which do not need the book to be on screen. */
    val content = EpubContent(publication)

    /** The reader's highlights: drawing them, and hearing about new and tapped ones. */
    val marks = EpubMarks(content)

    /** The lines the reader drew by hand on the pages. */
    val ink = EpubInkLayer()

    /** The pages as the screen shows them. */
    val screen = EpubScreen()

    private var typography = EpubTypography.DEFAULT

    /** The look of the pages: light, dark or sepia. Changing it repaints the pages on screen. */
    var paper: Paper = Paper.LIGHT
        set(chosen) {
            field = chosen
            navigator.value?.submitPreferences(typography.toPreferences(chosen))
            ink.dark = chosen == Paper.DARK
        }

    private val middleTapped = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    @OptIn(ExperimentalReadiumApi::class)
    private val middle = object : InputListener {
        override fun onTap(event: TapEvent): Boolean = middleTapped.tryEmit(Unit)
    }

    private val asked = MutableSharedFlow<PageAsk>(extraBufferCapacity = ASKS_KEPT, onBufferOverflow = DROP_OLDEST)

    /**
     * What the reader's hand asks of the pages: a tap at a side. The pages do nothing about it
     * themselves; whoever listens turns them with [turn].
     */
    val asks: Flow<PageAsk> get() = asked

    /** Each tap on the middle of the page, away from the sides that turn it. */
    val middleTaps: Flow<Unit> get() = middleTapped

    /** Where the pages open the next time they are shown: the saved place, then wherever they were hidden. */
    private var resumeAt: Locator? = start?.toLocator()

    /** Where the reader is now, and every later place. Nothing is emitted until the book is on screen. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val location: Flow<EpubLocation> = navigator.filterNotNull().flatMapLatest { shown ->
        shown.currentLocator.map { it.toLocation() }
    }

    /** Must be called on the main thread. Replaces whatever the container held. */
    @OptIn(ExperimentalReadiumApi::class)
    fun show(fragments: FragmentManager, containerId: Int, typography: EpubTypography) {
        this.typography = typography
        val factory = EpubNavigatorFactory(publication).createFragmentFactory(
            initialLocator = resumeAt,
            initialPreferences = typography.toPreferences(paper),
            configuration = EpubNavigatorFragment.Configuration().apply {
                selectionActionModeCallback = SelectionMenu(marks::selectionChosen)
                decorationTemplates[InkStyle::class] = EpubInkLayer.TEMPLATE
                // The container is already placed clear of the device's bars. Left to itself the
                // engine would keep the pages clear of them once more, and a spot on the container
                // would no longer be the same spot on the pages.
                shouldApplyInsetsPadding = false
            },
        )
        val created = factory.instantiate(checkNotNull(javaClass.classLoader), EpubNavigatorFragment::class.java.name)
        val fragment = created as? EpubNavigatorFragment ?: error("Readium made an unexpected fragment: $created")
        fragments.beginTransaction().replace(containerId, fragment, TAG).commitNow()
        // Taps at the sides are passed on and stop there; any other tap is one on the middle.
        fragment.addInputListener(Hands({ fragment.view?.width ?: 0 }, asked::tryEmit))
        // Keys still turn pages the engine's own way.
        fragment.addInputListener(DirectionalNavigationAdapter(fragment, tapEdges = emptySet()))
        fragment.addInputListener(middle)
        navigator.value = fragment
        marks.shownIn(fragment)
        ink.shownIn(fragment)
        screen.shownIn(fragment)
        fragment.lifecycleScope.launch {
            // Asked a few times at first as well: the page has no columns to tell of until its text is set.
            repeat(ASKS_WHILE_SETTLING) {
                openPages = lyingOpen(fragment)
                delay(SETTLING_MILLIS)
            }
            fragment.currentLocator.collect { openPages = lyingOpen(fragment) }
        }
    }

    /** Must be called on the main thread. Takes the pages off the screen; the book stays open. */
    fun hide(fragments: FragmentManager) {
        val shown = navigator.value ?: return
        resumeAt = shown.currentLocator.value
        navigator.value = null
        if (shown.isAdded) fragments.beginTransaction().remove(shown).commitNowAllowingStateLoss()
    }

    /**
     * Turns to the pages lying toward [toward], at once and without any effect of the engine's.
     * False when there are none that way, or the book is not on screen.
     */
    @OptIn(ExperimentalReadiumApi::class)
    fun turn(toward: Side): Boolean {
        val pages = navigator.value ?: return false
        val rightToLeft = pages.overflow.value.readingProgression == ReadingProgression.RTL
        val goesOn = toward == (if (rightToLeft) Side.LEFT else Side.RIGHT)
        return if (goesOn) pages.goForward(animated = false) else pages.goBackward(animated = false)
    }

    /**
     * How the book lies open on screen: at two pages when its text is set in two columns, and going
     * on toward the left when it is read from right to left. It is asked of the page whenever the
     * reader comes to another place, so it is as it was there.
     */
    var openPages: OpenPages = OpenPages()
        private set

    @OptIn(ExperimentalReadiumApi::class)
    private suspend fun lyingOpen(pages: EpubNavigatorFragment): OpenPages {
        val columns = pages.evaluateJavascript(COLUMNS)?.trim('"')?.toIntOrNull()
        val rightToLeft = pages.overflow.value.readingProgression == ReadingProgression.RTL
        return OpenPages(if (columns == 2) 2 else 1, if (rightToLeft) Side.LEFT else Side.RIGHT)
    }

    /** Jumps to a target from the book's table of contents. A target the book does not have is ignored. */
    fun goTo(target: String) {
        content.linkFor(target)?.let { navigator.value?.go(it, animated = false) }
    }

    /** The words a search found, marked where they stand. */
    val found = FoundWords { navigator.value }

    /** Goes to the place that is [progress] of the way through the whole book, from 0 to 1. */
    fun goToProgress(progress: Float) {
        val shown = navigator.value ?: return
        val share = progress.toDouble().coerceIn(0.0, 1.0)
        shown.lifecycleScope.launch { publication.locateProgression(share)?.let { shown.go(it, animated = false) } }
    }

    /** Jumps to a place the reader was at before, such as a bookmark. An address that does not parse is ignored. */
    fun goTo(place: EpubLocation) {
        val locator = place.toLocator() ?: return
        navigator.value?.go(locator, animated = false)
    }

    fun apply(typography: EpubTypography) {
        this.typography = typography
        navigator.value?.submitPreferences(typography.toPreferences(paper))
    }

    /** The text scale the pages are currently drawn with, where 1.0 is the book's own size. */
    internal fun shownFontScale(): Double? = navigator.value?.settings?.value?.fontSize

    /**
     * The book's file is closed a moment later, not at once: pages that have just been taken off
     * the screen may still be reading from it, and a file closed under them brings the whole app
     * down. Seen on a slow device, where a page was still loading as the book was closed.
     */
    override fun close() {
        Handler(Looper.getMainLooper()).postDelayed({ publication.close() }, CLOSING_GRACE_MILLIS)
    }

    private companion object {
        const val TAG = "epub-reading"
        const val CLOSING_GRACE_MILLIS = 2_000L

        /** A drag reports every move of the finger; more than this many waiting are not worth keeping. */
        const val ASKS_KEPT = 64
        const val ASKS_WHILE_SETTLING = 6
        const val SETTLING_MILLIS = 500L

        /** Asks the page how many columns its text is set in. */
        const val COLUMNS = "parseInt(getComputedStyle(document.documentElement).getPropertyValue('column-count'))"
    }
}

/**
 * Passes on taps at the sides of the pages and says they are dealt with, so that the engine does
 * not turn the pages itself.
 */
@OptIn(ExperimentalReadiumApi::class)
private class Hands(private val width: () -> Int, private val ask: (PageAsk) -> Boolean) : InputListener {
    override fun onTap(event: TapEvent): Boolean {
        val side = PageAsk.sideTappedAt(event.point.x, width()) ?: return false
        return ask(PageAsk.Turn(side))
    }
}

/** Marks the words a search found on the pages [shown] gives, when the book is on screen. */
class FoundWords internal constructor(private val shown: () -> EpubNavigatorFragment?) {
    /** Goes to a place found by a search and marks the found words there until another place is shown. */
    @OptIn(ExperimentalReadiumApi::class)
    fun show(place: EpubLocation) {
        val pages = shown() ?: return
        val locator = place.toLocator() ?: return
        pages.go(locator, animated = false)
        val mark = Decoration(FOUND, locator, Decoration.Style.Highlight(tint = HIGHLIGHT_YELLOW))
        pages.lifecycleScope.launch { pages.applyDecorations(listOf(mark), group = FOUND) }
    }

    /** Takes the mark off again. */
    @OptIn(ExperimentalReadiumApi::class)
    fun clear() {
        val pages = shown() ?: return
        pages.lifecycleScope.launch { pages.applyDecorations(emptyList(), group = FOUND) }
    }

    private companion object {
        const val FOUND = "found"
        const val HIGHLIGHT_YELLOW = 0xFFFFEB3B.toInt()
    }
}

internal fun Locator.toLocation() = EpubLocation(
    locator = toJSON().toString(),
    progress = (locations.totalProgression ?: 0.0).toFloat().coerceIn(0f, 1f),
)

/** A saved address that no longer parses is treated as no address: the book opens at the start. */
internal fun EpubLocation.toLocator(): Locator? = try {
    Locator.fromJSON(JSONObject(locator))
} catch (damaged: JSONException) {
    android.util.Log.w("EpubReading", "Ignoring a saved place that cannot be read", damaged)
    null
}

// Readium's preferences API is marked experimental; it is the only way to set text options.
@OptIn(ExperimentalReadiumApi::class)
private fun EpubTypography.toPreferences(paper: Paper) = EpubPreferences(
    theme = paper.readiumTheme,
    fontSize = fontSizePercent / PERCENT,
    fontFamily = when (font) {
        EpubFont.PUBLISHER -> null
        EpubFont.SERIF -> FontFamily.SERIF
        EpubFont.SANS_SERIF -> FontFamily.SANS_SERIF
    },
    lineHeight = when (lineSpacing) {
        LineSpacing.PUBLISHER -> null
        LineSpacing.NARROW -> NARROW_LINES
        LineSpacing.NORMAL -> NORMAL_LINES
        LineSpacing.WIDE -> WIDE_LINES
    },
    // Readium only applies a line height when the book's own styles are switched off.
    publisherStyles = if (lineSpacing == LineSpacing.PUBLISHER) null else false,
    scroll = false,
)

private const val PERCENT = 100.0
private const val NARROW_LINES = 1.2
private const val NORMAL_LINES = 1.5
private const val WIDE_LINES = 1.9

private val Paper.readiumTheme: Theme
    get() = when (this) {
        Paper.LIGHT -> Theme.LIGHT
        Paper.DARK -> Theme.DARK
        Paper.SEPIA -> Theme.SEPIA
    }
