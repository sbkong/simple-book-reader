package com.irochi.simplebookreader.app.epub

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.irochi.simplebookreader.domain.annotation.EpubHighlight

/**
 * Keeps the highlights drawn on the pages in step with the ones kept, passes on what the reader
 * marks or taps there, and shows the highlight they have open.
 */
@Composable
internal fun Marks(session: EpubSession, state: MarksState, marks: EpubMarksViewModel) {
    DrawnMarks(session, state.highlights)
    HeardMarks(session, marks)
    state.editing?.let { OpenHighlight(it, marks) }
}

@Composable
private fun DrawnMarks(session: EpubSession, highlights: List<EpubHighlight>) {
    LaunchedEffect(session, highlights) { session.show(highlights) }
}

@Composable
private fun HeardMarks(session: EpubSession, marks: EpubMarksViewModel) {
    LaunchedEffect(session) { marks.follow(session.marked, session.tapped) }
}

@Composable
private fun OpenHighlight(open: EpubHighlight, marks: EpubMarksViewModel) {
    HighlightDialog(open, marks.actionsFor(open))
}
