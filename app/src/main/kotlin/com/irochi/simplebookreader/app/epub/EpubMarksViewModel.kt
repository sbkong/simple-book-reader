package com.irochi.simplebookreader.app.epub

import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import com.irochi.simplebookreader.app.AppContainer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.irochi.simplebookreader.domain.annotation.EpubHighlight
import com.irochi.simplebookreader.domain.annotation.EpubHighlights
import com.irochi.simplebookreader.domain.annotation.HighlightColor
import com.irochi.simplebookreader.domain.annotation.MarkedText
import com.irochi.simplebookreader.domain.library.BookId
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** A book's highlights from front to back, and the one the reader has open to change, if any. */
data class MarksState(val highlights: List<EpubHighlight> = emptyList(), val editingId: String? = null) {
    val editing: EpubHighlight? get() = highlights.firstOrNull { it.id == editingId }
}

/** Gives each new highlight its id and time. Tests pass fixed ones. */
class MarkStamp(
    val newId: () -> String = { UUID.randomUUID().toString() },
    val now: () -> Long = System::currentTimeMillis,
)

/** The highlights and notes of one open EPUB. */
@HiltViewModel(assistedFactory = EpubMarksViewModel.Factory::class)
class EpubMarksViewModel(
    private val bookId: BookId,
    private val store: EpubHighlights,
    private val stamp: MarkStamp = MarkStamp(),
) : ViewModel() {
    /** How the app makes it: the book comes from the screen, the rest from what Hilt built. */
    @AssistedInject
    constructor(@Assisted bookId: String, container: AppContainer) :
        this(BookId(bookId), container.storage.epubHighlights)

    @AssistedFactory
    interface Factory {
        fun create(bookId: String): EpubMarksViewModel
    }

    private val mutableState = MutableStateFlow(MarksState())
    val state: StateFlow<MarksState> = mutableState.asStateFlow()

    /** New highlights take the colour the reader chose last. */
    private var color = HighlightColor.YELLOW

    init {
        viewModelScope.launch {
            store.of(bookId).collect { kept -> mutableState.update { it.copy(highlights = kept) } }
        }
    }

    /** The reader selected words and chose to highlight them, or to write a note about them. */
    fun marked(text: MarkedText) {
        val highlight = text.highlighted(stamp.newId(), color, stamp.now())
        viewModelScope.launch { store.add(bookId, highlight) }
        if (text.wantsNote) edit(highlight.id)
    }

    /** Opens a highlight so its colour and note can be changed. */
    fun edit(id: String) = mutableState.update { it.copy(editingId = id) }

    fun doneEditing() = mutableState.update { it.copy(editingId = null) }

    fun paint(chosen: HighlightColor) {
        color = chosen
        changeEdited { it.copy(color = chosen) }
    }

    /** An empty note is no note. */
    fun write(note: String) = changeEdited { it.copy(note = note.trim().ifEmpty { null }) }

    fun remove(highlight: EpubHighlight) {
        viewModelScope.launch { store.remove(bookId, highlight.id) }
    }

    /** Hears what the reader marks and taps on the pages for as long as it is collected. */
    suspend fun follow(marked: Flow<MarkedText>, tapped: Flow<String>): Unit = coroutineScope {
        launch { marked.collect(::marked) }
        tapped.collect(::edit)
    }

    /** What the reader can do to [highlight] while it is open. */
    fun actionsFor(highlight: EpubHighlight) = HighlightActions(::paint, ::write, { remove(highlight) }, ::doneEditing)

    private fun changeEdited(change: (EpubHighlight) -> EpubHighlight) {
        val edited = mutableState.value.editing ?: return
        viewModelScope.launch { store.add(bookId, change(edited)) }
    }
}
