package com.irochi.simplebookreader.app.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportResult
import com.irochi.simplebookreader.domain.library.Library
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Why the last import did not add a book. */
enum class ImportNotice { UNSUPPORTED, UNREADABLE, PASSWORD_PROTECTED, CORRUPTED }

class LibraryViewModel(library: Library, private val importBook: ImportBook) : ViewModel() {
    val books: StateFlow<List<Book>> =
        library.books().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val mutableNotice = MutableStateFlow<ImportNotice?>(null)
    val notice: StateFlow<ImportNotice?> = mutableNotice.asStateFlow()

    fun import(candidate: ImportCandidate) {
        viewModelScope.launch {
            mutableNotice.value = noticeFor(importBook(candidate))
        }
    }

    fun noticeShown() {
        mutableNotice.value = null
    }

    private fun noticeFor(result: ImportResult): ImportNotice? = when (result) {
        is ImportResult.Imported -> null
        ImportResult.Unsupported -> ImportNotice.UNSUPPORTED
        ImportResult.Unreadable -> ImportNotice.UNREADABLE
        ImportResult.PasswordProtected -> ImportNotice.PASSWORD_PROTECTED
        ImportResult.Corrupted -> ImportNotice.CORRUPTED
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
