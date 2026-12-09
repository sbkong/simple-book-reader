package com.irochi.simplebookreader.engine.epub

import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.SharedBook
import com.irochi.simplebookreader.domain.annotation.SharedBookmark
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.annotation.SharedPassage
import com.irochi.simplebookreader.domain.reading.Bookmark
import com.irochi.simplebookreader.domain.reading.BookmarkPlace
import com.irochi.simplebookreader.domain.reading.EpubLocation
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.content
import org.readium.r2.shared.util.mediatype.MediaType
import java.util.UUID

/** Turns one open EPUB's highlights and bookmarks into the form other readers exchange, and back. */
class EpubExchange internal constructor(private val publication: Publication, private val content: EpubContent) {
    /** What an annotation file should say about this book. */
    fun about(): SharedBook = SharedBook(publication.metadata.title.orEmpty(), publication.metadata.identifier)

    /** The highlight in the form other readers exchange, or null when its place can no longer be read. */
    fun shared(highlight: EpubHighlight): SharedHighlight? = highlight.location.toLocator()?.let { locator ->
        val passage = SharedPassage(
            source = locator.href.toString(),
            exact = highlight.text,
            prefix = locator.text.before.orEmpty(),
            suffix = locator.text.after.orEmpty(),
            progression = locator.locations.progression?.toFloat(),
        )
        SharedHighlight(highlight.id, passage, highlight.color, highlight.note, highlight.chapter, highlight.createdAt)
    }

    /**
     * The bookmark in the form other readers exchange, or null when it is not a readable place in
     * an EPUB. It quotes the words at its place: a reader such as Thorium 3.5.1 passes over a
     * bookmark that only says how far through a file it is.
     */
    suspend fun shared(bookmark: Bookmark): SharedBookmark? {
        val place = (bookmark.place as? BookmarkPlace.Epub)?.location
        return place?.toLocator()?.let { locator ->
            SharedBookmark(
                // The same bookmark gets the same id every time it is written.
                id = UUID.nameUUIDFromBytes(place.locator.toByteArray()).toString(),
                source = locator.href.toString(),
                progression = locator.locations.progression?.toFloat(),
                chapter = content.chapterOf(locator),
                createdAt = bookmark.createdAt,
                quote = wordsAt(locator),
            )
        }
    }

    /** The first words printed at or after a place, or null when the book has none there to read. */
    @OptIn(ExperimentalReadiumApi::class)
    private suspend fun wordsAt(locator: Locator): String? =
        publication.content(locator)?.iterator()?.let { firstWords(it) }

    /** A picture or an empty element may come first, so a few are passed over before giving up. */
    @OptIn(ExperimentalReadiumApi::class)
    private suspend fun firstWords(reading: Content.Iterator): String? {
        repeat(ELEMENTS_TO_LOOK_AT) {
            val words = wordsOf(reading.nextOrNull())
            if (words != null) return words
        }
        return null
    }

    @OptIn(ExperimentalReadiumApi::class)
    private fun wordsOf(element: Content.Element?): String? =
        (element as? Content.TextualElement)?.text?.trim()?.takeIf { it.isNotEmpty() }?.take(QUOTE_LENGTH)

    /** Where a bookmark from another reader is in this book, or null when the book has no such file. */
    fun placeOf(shared: SharedBookmark): EpubLocation? =
        locatorIn(shared.source, shared.progression, Locator.Text())?.toLocation()

    /** A place in one of the book's files, [progression] of the way through it. */
    private fun locatorIn(source: String, progression: Float?, text: Locator.Text): Locator? {
        val files = publication.readingOrder
        val index = files.indexOfFirst { it.href.toString().trimStart('/') == source.trimStart('/') }
        return files.getOrNull(index)?.let { file ->
            val within = (progression ?: 0f).coerceIn(0f, 1f)
            Locator(
                href = file.url(),
                mediaType = file.mediaType ?: MediaType.XHTML,
                title = file.title,
                locations = Locator.Locations(
                    progression = within.toDouble(),
                    totalProgression = (index + within).toDouble() / files.size,
                ),
                text = text,
            )
        }
    }

    /** A highlight from another reader placed in this book, or null when the book has no such file. */
    fun received(shared: SharedHighlight): EpubHighlight? {
        val quoted = Locator.Text(shared.passage.prefix, shared.passage.exact, shared.passage.suffix)
        return locatorIn(shared.passage.source, shared.passage.progression, quoted)?.let { locator ->
            EpubHighlight(
                id = shared.id,
                location = locator.toLocation(),
                text = shared.passage.exact,
                color = shared.color,
                note = shared.note,
                chapter = shared.chapter ?: content.chapterOf(locator),
                createdAt = shared.createdAt,
            )
        }
    }
}

private const val ELEMENTS_TO_LOOK_AT = 20

/** Enough words to find the place by, without copying out a whole paragraph. */
private const val QUOTE_LENGTH = 80
