package com.simplebookreader.engine.epub

import androidx.fragment.app.FragmentManager
import com.simplebookreader.domain.reading.EpubFont
import com.simplebookreader.domain.reading.EpubLocation
import com.simplebookreader.domain.reading.EpubTypography
import com.simplebookreader.domain.reading.LineSpacing
import com.simplebookreader.domain.reading.TocEntry
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import org.json.JSONException
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import java.io.Closeable

/**
 * One EPUB open for reading. [show] puts its pages into a container on screen; the reader turns
 * pages by swiping or tapping the edges. Close it when done.
 */
class EpubReading internal constructor(
    private val publication: Publication,
    start: EpubLocation?,
) : Closeable {
    private val navigator = MutableStateFlow<EpubNavigatorFragment?>(null)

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
        val factory = EpubNavigatorFactory(publication).createFragmentFactory(
            initialLocator = resumeAt,
            initialPreferences = typography.toPreferences(),
        )
        val created = factory.instantiate(checkNotNull(javaClass.classLoader), EpubNavigatorFragment::class.java.name)
        val fragment = created as? EpubNavigatorFragment ?: error("Readium made an unexpected fragment: $created")
        fragments.beginTransaction().replace(containerId, fragment, TAG).commitNow()
        fragment.addInputListener(DirectionalNavigationAdapter(fragment))
        navigator.value = fragment
    }

    /** Must be called on the main thread. Takes the pages off the screen; the book stays open. */
    fun hide(fragments: FragmentManager) {
        val shown = navigator.value ?: return
        resumeAt = shown.currentLocator.value
        navigator.value = null
        if (shown.isAdded) fragments.beginTransaction().remove(shown).commitNowAllowingStateLoss()
    }

    fun next() {
        navigator.value?.goForward(animated = false)
    }

    fun previous() {
        navigator.value?.goBackward(animated = false)
    }

    /** The book's table of contents in reading order. Each target can be given to [goTo]. */
    fun tableOfContents(): List<TocEntry<String>> = flatten(publication.tableOfContents, depth = 0).map { it.first }

    /** Jumps to a target from [tableOfContents]. A target the book does not have is ignored. */
    fun goTo(target: String) {
        val link = flatten(publication.tableOfContents, depth = 0).firstOrNull { it.first.target == target }?.second
        if (link != null) navigator.value?.go(link, animated = false)
    }

    /** Jumps to a place the reader was at before, such as a bookmark. An address that does not parse is ignored. */
    fun goTo(place: EpubLocation) {
        val locator = place.toLocator() ?: return
        navigator.value?.go(locator, animated = false)
    }

    fun apply(typography: EpubTypography) {
        navigator.value?.submitPreferences(typography.toPreferences())
    }

    /** The text scale the pages are currently drawn with, where 1.0 is the book's own size. */
    internal fun shownFontScale(): Double? = navigator.value?.settings?.value?.fontSize

    override fun close() = publication.close()

    private companion object {
        const val TAG = "epub-reading"
    }
}

/** A nested table of contents as a flat list in reading order, each entry with the link it came from. */
private fun flatten(links: List<Link>, depth: Int): List<Pair<TocEntry<String>, Link>> = links.flatMap { link ->
    listOf(TocEntry(link.title.orEmpty(), depth, link.href.toString()) to link) + flatten(link.children, depth + 1)
}

private fun Locator.toLocation() = EpubLocation(
    locator = toJSON().toString(),
    progress = (locations.totalProgression ?: 0.0).toFloat().coerceIn(0f, 1f),
)

/** A saved address that no longer parses is treated as no address: the book opens at the start. */
private fun EpubLocation.toLocator(): Locator? = try {
    Locator.fromJSON(JSONObject(locator))
} catch (damaged: JSONException) {
    android.util.Log.w("EpubReading", "Ignoring a saved place that cannot be read", damaged)
    null
}

// Readium's preferences API is marked experimental; it is the only way to set text options.
@OptIn(ExperimentalReadiumApi::class)
private fun EpubTypography.toPreferences() = EpubPreferences(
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
