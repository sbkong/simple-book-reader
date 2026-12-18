package com.irochi.simplebookreader.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.library.OpenTab
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.library.RememberedTabs
import com.irochi.simplebookreader.domain.library.Start
import com.irochi.simplebookreader.domain.library.TabMemory
import com.irochi.simplebookreader.domain.library.remembered
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The open books. They are remembered, so the app starts again with the books that were open. It
 * starts at the library all the same: the book that was on screen is [offered] to go on with.
 * Books that have left the library meanwhile do not come back.
 */
@HiltViewModel
class TabsViewModel @Inject constructor(private val memory: TabMemory, library: Library) : ViewModel() {
    /**
     * Null for the moment it takes to read what was open last time. It is screen state, so a
     * change is on screen at once and not a frame later.
     */
    var tabs: OpenTabs? by mutableStateOf(null)
        private set

    /**
     * The book that was on screen when the app was last used, until the reader has said whether
     * they go on with it. Null once they have, and where the library was on screen.
     */
    var offered: OpenTab? by mutableStateOf(null)
        private set

    /** Only the newest change needs writing. */
    private val toRemember = Channel<RememberedTabs>(Channel.CONFLATED)

    init {
        viewModelScope.launch {
            val last = lastOpen(library)
            val start = last.atHome()
            tabs = start.tabs
            offered = start.offered
            // The book stays remembered as the one being read until the reader has answered, so
            // that it is offered again if the app is closed before they do.
            toRemember.trySend(last.remembered())
            keepRemembering()
        }
    }

    /** The books that were open last time and are still in the library. */
    private suspend fun lastOpen(library: Library): OpenTabs = memory.remembered().among(library.books().first())

    /** Writes each change after the one before it, so the last change is what stays remembered. */
    private suspend fun keepRemembering() {
        for (latest in toRemember) memory.remember(latest)
    }

    fun change(to: OpenTabs) {
        // Whatever the reader does with the open books answers what was offered.
        offered = null
        tabs = to
        toRemember.trySend(to.remembered())
    }

    /**
     * Changes the open books from what they are at this moment. Two changes one right after the
     * other, as when two books are deleted together, then build on each other; a change worked
     * out from the tabs as the screen last drew them would undo the one before it.
     */
    fun alter(by: (OpenTabs) -> OpenTabs) {
        tabs?.let { change(by(it)) }
    }

    /** The reader goes on with the book offered: it is on screen again. */
    fun goOn() = alter { Start(it, offered).goneOn() }

    /** The reader stays at the library. The book keeps its tab, and is not offered the next time. */
    fun stay() = alter { it }
}
