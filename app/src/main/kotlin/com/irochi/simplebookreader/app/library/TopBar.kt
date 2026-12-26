package com.irochi.simplebookreader.app.library

/** The bars the library has at its top, one at a time. */
internal enum class TopBar { PICKING, SEARCH, FOLDER, LIBRARY }

/**
 * Which bar is at the top: the one for ticked books first, then the one for looking for a title,
 * then the folder's, then the library's own.
 */
internal fun barFor(top: TopState, arrange: Arrange): TopBar = when {
    top.picked.picking -> TopBar.PICKING
    arrange.state.searching -> TopBar.SEARCH
    top.folder != null -> TopBar.FOLDER
    else -> TopBar.LIBRARY
}
