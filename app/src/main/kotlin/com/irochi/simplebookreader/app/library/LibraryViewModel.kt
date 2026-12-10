package com.irochi.simplebookreader.app.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.BookKey
import com.irochi.simplebookreader.domain.library.DeleteBook
import com.irochi.simplebookreader.domain.library.Folders
import com.irochi.simplebookreader.domain.library.ImportBook
import com.irochi.simplebookreader.domain.library.ImportCandidate
import com.irochi.simplebookreader.domain.library.ImportResult
import com.irochi.simplebookreader.domain.library.Library
import com.irochi.simplebookreader.domain.library.NoShelfMemory
import com.irochi.simplebookreader.domain.library.ReadingHistory
import com.irochi.simplebookreader.domain.library.ShelfMemory
import com.irochi.simplebookreader.domain.library.recentBooks
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The picked file, the title of the book it matches, and a name that is free for a second copy. */
data class DuplicateFound(val candidate: ImportCandidate, val existingTitle: String, val suggestedTitle: String)

/**
 * A picked file that opens only with a password, waiting for the reader to type it. [underTitle]
 * is the name they chose if it is a second copy, and [wrong] says the last password did not open it.
 */
data class PasswordAsked(
    val candidate: ImportCandidate,
    val underTitle: String?,
    val wrong: Boolean,
    /** The password just typed is being tried; a large file takes a moment. */
    val checking: Boolean = false,
)

/** Why the last import did not add a book. */
enum class ImportNotice { UNSUPPORTED, UNREADABLE, CORRUPTED, RIGHTS_PROTECTED }

/** What the library screen can do to the library besides showing it. */
class LibraryActions(
    val importBook: ImportBook,
    val deleteBook: DeleteBook,
    val folders: Folders,
    val history: ReadingHistory,
    /** Makes the covers that are missing and says how many it made. */
    val restoreCovers: suspend () -> Int = { 0 },
    val shelf: ShelfMemory = NoShelfMemory,
)

@HiltViewModel
class LibraryViewModel(
    library: Library,
    private val actions: LibraryActions,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {
    /** How the app makes it: with the device's clock. */
    @Inject
    constructor(library: Library, actions: LibraryActions) : this(library, actions, System::currentTimeMillis)

    private val importBook get() = actions.importBook

    /** Ticking books and deleting the ticked ones. */
    val picking = BookPicking(viewModelScope, actions.deleteBook)

    /** The folders, and which shelf is on screen. */
    val shelves = Shelves(viewModelScope, actions.folders, memory = actions.shelf)

    val books: StateFlow<List<Book>> =
        library.books().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    private val mutableCoversRestored = MutableStateFlow(0)

    /** How many missing covers were made when the library opened; the shelf looks again when it changes. */
    val coversRestored: StateFlow<Int> = mutableCoversRestored.asStateFlow()

    init {
        viewModelScope.launch { mutableCoversRestored.value = actions.restoreCovers() }
    }

    /** The books read most recently, latest first. */
    val recent: StateFlow<List<Book>> = combine(library.books(), actions.history.lastReads(), ::recentBooks)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    /** When each book was last opened, for putting the shelf in that order. */
    val lastReads: StateFlow<Map<BookId, Long>> = actions.history.lastReads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    /** The order of the books, covers or lines, and looking for a title. */
    val arranging = Arranging(viewModelScope, actions.shelf)

    /** The reader opened the book: it becomes the one read most recently. */
    fun opened(book: Book) {
        viewModelScope.launch { actions.history.opened(book.id, now()) }
    }

    private val mutableNotice = MutableStateFlow<ImportNotice?>(null)
    val notice: StateFlow<ImportNotice?> = mutableNotice.asStateFlow()

    private val mutableDuplicate = MutableStateFlow<DuplicateFound?>(null)

    /** A picked file that is already in the library, waiting for the reader to say what to do. */
    val duplicate: StateFlow<DuplicateFound?> = mutableDuplicate.asStateFlow()

    private val mutablePassword = MutableStateFlow<PasswordAsked?>(null)

    /** A picked file that needs its password before it can be added. */
    val password: StateFlow<PasswordAsked?> = mutablePassword.asStateFlow()

    fun import(candidate: ImportCandidate) {
        viewModelScope.launch { took(Asked(candidate, null), importBook(candidate)) }
    }

    /**
     * The reader typed the password for the file that is waiting and chose whether the library's
     * copy loses the protection. The question stays until the password is checked.
     */
    fun unlockWith(key: BookKey) {
        val waiting = mutablePassword.value?.takeUnless { it.checking } ?: return
        mutablePassword.value = waiting.copy(checking = true)
        val asked = Asked(waiting.candidate, waiting.underTitle)
        viewModelScope.launch { took(asked, importBook(asked.candidate, asked.underTitle, key)) }
    }

    /** The reader does not want to open the protected file after all. */
    fun dismissPassword() {
        mutablePassword.value = null
    }

    /** The reader wants the file once more, under [title]. An empty name falls back to the suggested one. */
    fun addDuplicateAs(title: String) {
        val found = mutableDuplicate.value ?: return
        mutableDuplicate.value = null
        val name = title.trim().ifEmpty { found.suggestedTitle }
        viewModelScope.launch { took(Asked(found.candidate, name), importBook(found.candidate, underTitle = name)) }
    }

    /** The reader does not want a second copy. */
    fun dismissDuplicate() {
        mutableDuplicate.value = null
    }

    /** What was asked for: the file, and the name chosen for it when it is a second copy. */
    private class Asked(val candidate: ImportCandidate, val underTitle: String?)

    private fun took(asked: Asked, result: ImportResult) {
        mutablePassword.value = passwordQuestion(asked, result)
        if (result is ImportResult.AlreadyInLibrary) {
            mutableDuplicate.value = DuplicateFound(asked.candidate, result.existing.title, result.suggestedTitle)
        } else {
            mutableNotice.value = noticeFor(result)
        }
    }

    /** The question to ask when the file needs a password, or needs another one; otherwise none. */
    private fun passwordQuestion(asked: Asked, result: ImportResult): PasswordAsked? = when (result) {
        ImportResult.PasswordProtected -> PasswordAsked(asked.candidate, asked.underTitle, wrong = false)
        ImportResult.WrongPassword -> PasswordAsked(asked.candidate, asked.underTitle, wrong = true)
        else -> null
    }

    fun noticeShown() {
        mutableNotice.value = null
    }

    private fun noticeFor(result: ImportResult): ImportNotice? = when (result) {
        ImportResult.Unsupported -> ImportNotice.UNSUPPORTED
        ImportResult.Unreadable -> ImportNotice.UNREADABLE
        ImportResult.Corrupted -> ImportNotice.CORRUPTED
        ImportResult.RightsProtected -> ImportNotice.RIGHTS_PROTECTED
        // These are answered with a question or with the book itself, not with a notice.
        else -> null
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
