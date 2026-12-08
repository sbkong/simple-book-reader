package com.irochi.simplebookreader.domain.reading

import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.library.PageCount

private fun lastPage(pageCount: PageCount) = PageIndex(pageCount.value - 1)

/** Where a book opens: the page the reader stopped on if it still exists, otherwise the nearest valid page. */
fun startingPage(saved: PageIndex?, pageCount: PageCount): PageIndex {
    val last = lastPage(pageCount)
    return when {
        saved == null -> PageIndex(0)
        saved.value > last.value -> last
        else -> saved
    }
}

fun nextPage(current: PageIndex, pageCount: PageCount): PageIndex =
    if (current.value >= lastPage(pageCount).value) current else PageIndex(current.value + 1)

fun previousPage(current: PageIndex): PageIndex =
    if (current.value == 0) current else PageIndex(current.value - 1)
