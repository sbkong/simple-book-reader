package com.irochi.simplebookreader.app.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.Folders
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportResult
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.library.ReadingHistory
import com.irochi.simplebookreader.domain.library.recentBooks
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The picked file, the title of the book it matches, and a name that is free for a second copy. */
data class DuplicateFound(val candidate: ImportCandidate, val existingTitle: String, val suggestedTitle: String)

/** Why the last import did not add a book. */
enum class ImportNotice { UNSUPPORTED, UNREADABLE, PASSWORD_PROTECTED, CORRUPTED }

/** What the library screen can do to the library besides showing it. */
class LibraryActions(
    val importBook: ImportBook,
    val deleteBook: DeleteBook,
    val folders: Folders,
    val history: ReadingHistory,
)

class LibraryViewModel(
    library: Library,
    private val actions: LibraryActions,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    private val importBook get() = actions.importBook

    /** Ticking books and deleting the ticked ones. */
    val picking = BookPicking(viewModelScope, actions.deleteBook)

    /** The folders, and which shelf is on screen. */
    val shelves = Shelves(viewModelScope, actions.folders)

    val books: StateFlow<List<Book>> =
        library.books().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** The books read most recently, latest first. */
    val recent: StateFlow<List<Book>> = combine(library.books(), actions.history.lastReads(), ::recentBooks)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** The reader opened the book: it becomes the one read most recently. */
    fun opened(book: Book) {
        viewModelScope.launch { actions.history.opened(book.id, now()) }
    }

    private val mutableNotice = MutableStateFlow<ImportNotice?>(null)
    val notice: StateFlow<ImportNotice?> = mutableNotice.asStateFlow()

    private val mutableDuplicate = MutableStateFlow<DuplicateFound?>(null)

    /** A picked file that is already in the library, waiting for the reader to say what to do. */
    val duplicate: StateFlow<DuplicateFound?> = mutableDuplicate.asStateFlow()

    fun import(candidate: ImportCandidate) {
        viewModelScope.launch { took(candidate, importBook(candidate)) }
    }

    /** The reader wants the file once more, under [title]. An empty name falls back to the suggested one. */
    fun addDuplicateAs(title: String) {
        val found = mutableDuplicate.value ?: return
        mutableDuplicate.value = null
        val name = title.trim().ifEmpty { found.suggestedTitle }
        viewModelScope.launch { took(found.candidate, importBook(found.candidate, underTitle = name)) }
    }

    /** The reader does not want a second copy. */
    fun dismissDuplicate() {
        mutableDuplicate.value = null
    }

    private fun took(candidate: ImportCandidate, result: ImportResult) {
        if (result is ImportResult.AlreadyInLibrary) {
            mutableDuplicate.value = DuplicateFound(candidate, result.existing.title, result.suggestedTitle)
        } else {
            mutableNotice.value = noticeFor(result)
        }
    }

    fun noticeShown() {
        mutableNotice.value = null
    }

    private fun noticeFor(result: ImportResult): ImportNotice? = when (result) {
        is ImportResult.Imported, is ImportResult.AlreadyInLibrary -> null
        ImportResult.Unsupported -> ImportNotice.UNSUPPORTED
        ImportResult.Unreadable -> ImportNotice.UNREADABLE
        ImportResult.PasswordProtected -> ImportNotice.PASSWORD_PROTECTED
        ImportResult.Corrupted -> ImportNotice.CORRUPTED
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
