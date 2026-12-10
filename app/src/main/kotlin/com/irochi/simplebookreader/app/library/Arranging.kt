package com.irochi.simplebookreader.app.library

import com.irochi.simplebookreader.domain.library.Arrangement
import com.irochi.simplebookreader.domain.library.BookOrder
import com.irochi.simplebookreader.domain.library.ShelfLook
import com.irochi.simplebookreader.domain.library.ShelfMemory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * How the shelves are arranged, and the words the reader is looking for among the titles.
 * [sought] is null while the reader is not looking for anything.
 */
data class ArrangedState(val arrangement: Arrangement = Arrangement(), val sought: String? = null) {
    val searching: Boolean get() = sought != null
}

/** Arranging the library: the order of the books, covers or lines, and looking for a title. */
class Arranging(private val scope: CoroutineScope, private val memory: ShelfMemory) {
    private val mutableState = MutableStateFlow(ArrangedState())
    val state: StateFlow<ArrangedState> = mutableState.asStateFlow()

    init {
        // The library opens arranged as it was left.
        scope.launch { memory.arrangement().let { kept -> mutableState.update { it.copy(arrangement = kept) } } }
    }

    fun order(by: BookOrder) = arrange { it.copy(order = by) }

    fun look(like: ShelfLook) = arrange { it.copy(look = like) }

    /** Starts looking for a title, with nothing typed yet. */
    fun search() = mutableState.update { it.copy(sought = it.sought.orEmpty()) }

    /** The reader typed [words]: only the titles holding them stay on the shelf. */
    fun seek(words: String) = mutableState.update { it.copy(sought = words) }

    /** Stops looking: every book is on the shelf again. */
    fun stopSearching() = mutableState.update { it.copy(sought = null) }

    private fun arrange(change: (Arrangement) -> Arrangement) {
        val next = change(mutableState.value.arrangement)
        mutableState.update { it.copy(arrangement = next) }
        scope.launch { memory.remember(next) }
    }
}
