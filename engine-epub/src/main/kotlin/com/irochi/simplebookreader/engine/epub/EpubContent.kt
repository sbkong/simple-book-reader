package com.irochi.simplebookreader.engine.epub

import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.SharedBook
import com.irochi.simplebookreader.domain.annotation.SharedHighlight
import com.irochi.simplebookreader.domain.annotation.SharedPassage
import com.irochi.simplebookreader.domain.reading.EpubLocation
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.TextRange
import com.irochi.simplebookreader.domain.reading.TocEntry
import com.irochi.simplebookreader.domain.reading.snippetAround
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.search.SearchIterator
import org.readium.r2.shared.publication.services.search.search
import org.readium.r2.shared.util.mediatype.MediaType

/** What can be asked of an open EPUB without it being on screen: its contents and where words appear. */
class EpubContent internal constructor(private val publication: Publication) {
    /** The book's table of contents in reading order. Each target can be given to [EpubReading.goTo]. */
    fun tableOfContents(): List<TocEntry<String>> = entries().map { it.first }

    /** The link a contents target came from, or null for a target the book does not have. */
    internal fun linkFor(target: String): Link? = entries().firstOrNull { it.first.target == target }?.second

    /**
     * Every place [query] appears in the book, from front to back, found chapter by chapter as the
     * flow is collected. Stops after [limit] matches. Readium's search is marked experimental.
     */
    @OptIn(ExperimentalReadiumApi::class)
    fun search(query: String, limit: Int = MAX_HITS): Flow<SearchHit<EpubLocation>> = flow {
        val results = if (query.isBlank()) null else publication.search(query.trim())
        if (results == null) return@flow
        try {
            var remaining = limit
            var batch = results.nextBatch()
            while (batch != null && remaining > 0) {
                batch.take(remaining).forEach { emit(it.toHit()) }
                remaining -= batch.size
                batch = results.nextBatch()
            }
        } finally {
            results.close()
        }
    }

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

    /** A highlight from another reader placed in this book, or null when the book has no such file. */
    fun received(shared: SharedHighlight): EpubHighlight? {
        val files = publication.readingOrder
        val index = files.indexOfFirst { it.href.toString().trimStart('/') == shared.passage.source.trimStart('/') }
        return files.getOrNull(index)?.let { file ->
            val within = (shared.passage.progression ?: 0f).coerceIn(0f, 1f)
            val locator = Locator(
                href = file.url(),
                mediaType = file.mediaType ?: MediaType.XHTML,
                title = file.title,
                locations = Locator.Locations(
                    progression = within.toDouble(),
                    totalProgression = (index + within).toDouble() / files.size,
                ),
                text = Locator.Text(shared.passage.prefix, shared.passage.exact, shared.passage.suffix),
            )
            EpubHighlight(
                id = shared.id,
                location = locator.toLocation(),
                text = shared.passage.exact,
                color = shared.color,
                note = shared.note,
                chapter = shared.chapter ?: chapterOf(locator),
                createdAt = shared.createdAt,
            )
        }
    }

    /** The title of the contents entry for the file a place is in, when the book gives one. */
    internal fun chapterOf(locator: Locator): String? {
        val file = locator.href.toString()
        val entry = entries().firstOrNull { it.second.href.toString().substringBefore('#') == file }
        return (entry?.first?.title ?: locator.title)?.takeIf { it.isNotBlank() }
    }

    private fun entries() = flatten(publication.tableOfContents, depth = 0)

    private companion object {
        const val MAX_HITS = 500
    }
}

@OptIn(ExperimentalReadiumApi::class)
private suspend fun SearchIterator.nextBatch(): List<Locator>? = next().getOrNull()?.locators

/** A nested table of contents as a flat list in reading order, each entry with the link it came from. */
private fun flatten(links: List<Link>, depth: Int): List<Pair<TocEntry<String>, Link>> = links.flatMap { link ->
    listOf(TocEntry(link.title.orEmpty(), depth, link.href.toString()) to link) + flatten(link.children, depth + 1)
}

/** A match Readium found, with the text it reported around it. */
private fun Locator.toHit(): SearchHit<EpubLocation> {
    val before = text.before.orEmpty()
    val matched = text.highlight.orEmpty().ifEmpty { " " }
    val range = TextRange(before.length, matched.length)
    val around = snippetAround(before + matched + text.after.orEmpty(), range, SNIPPET_CONTEXT)
    return SearchHit(toLocation(), range, around)
}

private const val SNIPPET_CONTEXT = 40
