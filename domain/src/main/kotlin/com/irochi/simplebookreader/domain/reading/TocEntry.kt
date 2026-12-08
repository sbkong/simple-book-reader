package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex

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
