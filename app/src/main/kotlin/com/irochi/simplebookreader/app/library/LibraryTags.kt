package com.irochi.simplebookreader.app.library

import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.FolderId

/** Names UI tests use to find parts of the library screen. */
object LibraryTags {
    const val RECENT = "library-recent"

    fun recent(id: BookId) = "library-recent-${id.value}"

    const val PICK_ALL = "library-pick-all"
    const val MOVE_PICKED = "library-move-picked"
    const val ALL_BOOKS = "library-all-books"
    const val NEW_FOLDER = "library-new-folder"
    const val FOLDER_NAME = "library-folder-name"
    const val MOVE_FOLDER = "library-move-folder"
    const val RENAME_FOLDER = "library-rename-folder"
    const val REMOVE_FOLDER = "library-remove-folder"
    const val MOVE_OUT = "library-move-out"
    const val MOVE_TO_NEW = "library-move-to-new"

    fun folder(id: FolderId) = "library-folder-${id.value}"

    fun moveTo(id: FolderId) = "library-move-to-${id.value}"

    const val DUPLICATE_NAME = "library-duplicate-name"
    const val PASSWORD = "library-password"
    const val PASSWORD_REMOVE = "library-password-remove"
    const val PASSWORD_KEEP = "library-password-keep"
    const val PASSWORD_CANCEL = "library-password-cancel"
    const val PASSWORD_CHECKING = "library-password-checking"
    const val STOP_PICKING = "library-stop-picking"
    const val DELETE_PICKED = "library-delete-picked"
    const val ADD = "library-add"
    const val SEARCH = "library-search"
    const val SEARCH_FIELD = "library-search-field"
    const val SEARCH_CLOSE = "library-search-close"
    const val ARRANGE = "library-arrange"

    /** A book shown as a line of the list. */
    fun line(id: BookId) = "library-line-${id.value}"
}
