package com.irochi.simplebookreader.engine.epub

import com.irochi.simplebookreader.domain.reading.MOST_MATCHES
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

    /** Turns this book's highlights and bookmarks into the form other readers exchange, and back. */
    val exchange = EpubExchange(publication, this)

    /** The title of the contents entry for the file a place is in, when the book gives one. */
    internal fun chapterOf(locator: Locator): String? {
        val file = locator.href.toString()
        val entry = entries().firstOrNull { it.second.href.toString().substringBefore('#') == file }
        return (entry?.first?.title ?: locator.title)?.takeIf { it.isNotBlank() }
    }

    private fun entries() = flatten(publication.tableOfContents, depth = 0)

    private companion object {
        const val MAX_HITS = MOST_MATCHES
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
