package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.domain.PageIndex

/** Names UI tests use to find parts of the reader screen. */
object ReaderTags {
    const val PAGE = "reader-page"
    const val PAGE_SLIDER = "reader-page-slider"
    const val PAGE_INDICATOR = "reader-page-indicator"
    const val VIEW_OPTIONS = "reader-view-options"
    const val ZOOM_LOCK = "reader-zoom-lock"
    const val PASSWORD = "reader-password"
    const val PASSWORD_OPEN = "reader-password-open"
    const val PASSWORD_REMOVE = "reader-password-remove"
    const val PASSWORD_CHECKING = "reader-password-checking"

    const val PAGE_EDIT = "reader-page-edit"
    const val PAGE_EDIT_WORKING = "reader-page-edit-working"

    /** One of two pages on screen, offered as the page to change. */
    fun pageToEdit(page: PageIndex) = "reader-page-to-edit-${page.pageNumber}"

    fun pageImage(page: PageIndex) = "reader-page-image-${page.pageNumber}"

    /** A page kept ready beside the one being read, which a turn brings in. */
    fun pageBeside(page: PageIndex) = "reader-page-beside-${page.pageNumber}"
}
