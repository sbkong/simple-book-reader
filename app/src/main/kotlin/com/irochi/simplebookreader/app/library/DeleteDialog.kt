package com.irochi.simplebookreader.app.library

import com.irochi.simplebookreader.app.common.appearing
import androidx.compose.ui.Modifier
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.Book

/**
 * Asks before deleting, and says what goes with the books and what stays. One book is asked about
 * by name; several by how many there are.
 */
@Composable
fun DeleteDialog(books: List<Book>, onDelete: () -> Unit, onCancel: () -> Unit) {
    val single = books.singleOrNull()
    val question = if (single != null) {
        stringResource(R.string.delete_title, single.title)
    } else {
        pluralStringResource(R.plurals.delete_title_many, books.size, books.size)
    }
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier.appearing(),
        title = { Text(question) },
        text = { Text(stringResource(R.string.delete_message)) },
        confirmButton = { TextButton(onDelete) { Text(stringResource(R.string.delete_confirm)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.duplicate_cancel)) } },
    )
}
