package com.irochi.simplebookreader.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.library.OpenTabs
import com.irochi.simplebookreader.domain.library.RememberedTabs
import com.irochi.simplebookreader.domain.library.TabMemory
import com.irochi.simplebookreader.domain.library.remembered
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The open books. They are remembered, so the app starts again with the books that were open and
 * the one that was on screen. Books that have left the library meanwhile do not come back.
 */
@HiltViewModel
class TabsViewModel @Inject constructor(private val memory: TabMemory, library: Library) : ViewModel() {
    /**
     * Null for the moment it takes to read what was open last time. It is screen state, so a
     * change is on screen at once and not a frame later.
     */
    var tabs: OpenTabs? by mutableStateOf(null)
        private set

    /** Only the newest change needs writing. */
    private val toRemember = Channel<RememberedTabs>(Channel.CONFLATED)

    init {
        viewModelScope.launch {
            change(lastOpen(library))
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
}
