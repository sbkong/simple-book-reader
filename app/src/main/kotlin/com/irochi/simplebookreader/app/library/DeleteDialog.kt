package com.irochi.simplebookreader.app.library

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.Book

/** Asks before deleting, and says what goes with the book and what stays. */
@Composable
fun DeleteDialog(book: Book, onDelete: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.delete_title, book.title)) },
        text = { Text(stringResource(R.string.delete_message)) },
        confirmButton = { TextButton(onDelete) { Text(stringResource(R.string.delete_confirm)) } },
        dismissButton = { TextButton(onCancel) { Text(stringResource(R.string.duplicate_cancel)) } },
    )
}
