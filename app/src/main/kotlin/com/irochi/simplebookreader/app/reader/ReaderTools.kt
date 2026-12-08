package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.app.annotate.WetInk
import kotlinx.coroutines.Job

/** What an open paged book is read and annotated with. Tests pass fakes. */
class ReaderTools(
    val openPages: (Book) -> PageSource,
    val deskFor: (Book, AnnotationFile) -> AnnotationDesk,
    /** The reader asked for a copy of the book; the second value saves what is waiting and must be waited for. */
    val onExport: (Book, () -> Job) -> Unit,
    /** Draws pen lines with little delay; null draws them the ordinary way. */
    val wetInk: WetInk? = null,
)
