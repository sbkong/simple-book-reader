package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * One line of a book's table of contents. [depth] is 0 at the top level. [target] is where the
 * line leads, in whatever form the book's engine uses, or null when it leads nowhere.
 */
data class TocEntry<out T>(val title: String, val depth: Int, val target: T?) {
    init {
        require(depth >= 0) { "An entry cannot be above the top level: $depth" }
    }
}

/**
 * The position in [contents] of the entry the reader is in on [page]: the one that starts closest
 * before or at the page, and of several starting on the same page the last. Null before the first
 * entry or when no entry has a page.
 */
fun entryBeingRead(contents: List<TocEntry<PageIndex>>, page: PageIndex): Int? {
    var found: Int? = null
    var foundStart = -1
    contents.forEachIndexed { position, entry ->
        val start = entry.target?.value
        if (start != null && start <= page.value && start >= foundStart) {
            found = position
            foundStart = start
        }
    }
    return found
}

/**
 * The position in an EPUB's [contents] of the chapter the reader is in. An EPUB says where the
 * reader is with an address ([locator]) that names the file being read, and each entry leads to a
 * file, perhaps to a spot inside it. The first entry for the file is the one marked: which of
 * several spots in one file has been reached cannot be told from the address. Null when no entry
 * leads to the file.
 */
fun chapterBeingRead(contents: List<TocEntry<String>>, locator: String): Int? {
    val file = fileOf(locator) ?: return null
    return contents.indexOfFirst { it.target?.substringBefore(SPOT) == file }.takeIf { it >= 0 }
}

/** What the chapter at [locator] is called in the [contents], or null when it has no entry or no name. */
fun chapterTitleAt(contents: List<TocEntry<String>>, locator: String): String? =
    chapterBeingRead(contents, locator)?.let { contents[it].title }?.takeIf { it.isNotBlank() }

private fun fileOf(locator: String): String? =
    runCatching { Json.parseToJsonElement(locator).jsonObject["href"]?.jsonPrimitive?.content }
        .getOrNull()
        ?.substringBefore(SPOT)

private const val SPOT = '#'
