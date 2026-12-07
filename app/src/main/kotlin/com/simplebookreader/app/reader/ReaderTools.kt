package com.simplebookreader.app.reader

import com.simplebookreader.app.annotate.AnnotationDesk
import com.simplebookreader.domain.annotation.AnnotationFile
import com.simplebookreader.domain.library.Book

/** What an open paged book is read and annotated with. Tests pass fakes. */
class ReaderTools(
    val openPages: (Book) -> PageSource,
    val deskFor: (Book, AnnotationFile) -> AnnotationDesk,
)
