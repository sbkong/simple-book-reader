package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.library.Book

/** What an open paged book is read and annotated with. Tests pass fakes. */
class ReaderTools(
    val openPages: (Book) -> PageSource,
    val deskFor: (Book, AnnotationFile) -> AnnotationDesk,
    /** The reader asked for a copy of the book with their annotations in it. */
    val onExport: (ExportRequest) -> Unit,
    /** Draws pen lines with little delay; null draws them the ordinary way. */
    val wetInk: WetInk? = null,
    /**
     * Puts a blank page into the book, takes a page out or turns one. The book as it is afterwards,
     * or null when it could not be done.
     */
    val editPages: suspend (Book, PageEdit) -> Book? = { _, _ -> null },
)
