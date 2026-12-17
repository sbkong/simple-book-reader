package com.irochi.simplebookreader.app.reader

import com.irochi.simplebookreader.app.annotate.AnnotationDesk
import com.irochi.simplebookreader.app.annotate.ExportRequest
import com.irochi.simplebookreader.app.annotate.PenHand
import com.irochi.simplebookreader.app.annotate.WetInk
import com.irochi.simplebookreader.domain.annotation.AnnotationFile
import com.irochi.simplebookreader.domain.annotation.PageEdit
import com.irochi.simplebookreader.domain.library.Book

/** What an open paged book is read and annotated with. Tests pass fakes. */
class ReaderTools(
    val openPages: (Book) -> PageSource,
    val deskFor: (Book, AnnotationFile) -> AnnotationDesk,
    /**
     * The reader asked for a copy of the book with their annotations in it. Null for a book that
     * is no file of the reader's, as the app's own sample book is not: of such a book no copy is
     * made, and its pages are not changed either.
     */
    val onExport: ((ExportRequest) -> Unit)?,
    /** Draws pen lines with little delay; null draws them the ordinary way. */
    val wetInk: WetInk? = null,
    /** Whether a touch that lands is the hand resting beside a pen in use; see [PenHand.restsAsHand]. */
    val restingHand: (pen: Boolean) -> Boolean = { false },
    /** Changing the book's pages, and taking the last change back. */
    val pageChanges: PageChanges = PageChanges(),
)

/**
 * What changes the pages of a book's file. [make] puts a blank page in, takes a page out or turns
 * one; [takeBack] undoes the last change while [canTakeBack] says it still can. Each gives the
 * book as it is afterwards, or null when it could not be done.
 */
class PageChanges(
    val make: suspend (Book, PageEdit) -> Book? = { _, _ -> null },
    val takeBack: suspend (Book) -> Book? = { null },
    val canTakeBack: (Book) -> Boolean = { false },
)
