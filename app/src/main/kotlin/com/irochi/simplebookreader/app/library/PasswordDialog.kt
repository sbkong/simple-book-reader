package com.irochi.simplebookreader.app.library

import com.irochi.simplebookreader.app.common.appearing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.library.BookKey

/**
 * Asks for the password of a protected PDF the reader picked, and whether the library's copy
 * should lose the protection. After a wrong password it asks again.
 */
@Composable
fun PasswordDialog(asked: PasswordAsked, onUnlock: (BookKey) -> Unit, onDismiss: () -> Unit) {
    val typed = remember(asked.candidate) { TextFieldState() }
    // A wrong password is a new question, so the field is empty again once the try is over.
    LaunchedEffect(asked) { if (!asked.checking) typed.clearText() }
    val answer = { remove: Boolean -> onUnlock(BookKey(typed.text.toString(), removeProtection = remove)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.appearing(),
        title = { Text(stringResource(R.string.password_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.password_message, asked.candidate.fileName))
                OutlinedSecureTextField(
                    state = typed,
                    modifier = Modifier.testTag(LibraryTags.PASSWORD),
                    label = { Text(stringResource(R.string.password_field)) },
                    isError = asked.wrong,
                    supportingText = wrongNote(asked.wrong),
                )
                Text(stringResource(R.string.password_question), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(R.string.password_note), style = MaterialTheme.typography.bodySmall)
                if (asked.checking) Checking()
            }
        },
        confirmButton = { Choices(typed.text.isNotEmpty() && !asked.checking, answer) },
        dismissButton = {
            TextButton(onDismiss, Modifier.testTag(LibraryTags.PASSWORD_CANCEL)) {
                Text(stringResource(R.string.password_cancel))
            }
        },
    )
}

/** The sign that the password just typed is being tried. */
@Composable
private fun Checking() {
    LinearProgressIndicator(Modifier.fillMaxWidth().testTag(LibraryTags.PASSWORD_CHECKING))
}

/** The two ways to add the book: with the protection taken off the copy, or left on. */
@Composable
private fun Choices(ready: Boolean, answer: (Boolean) -> Unit) {
    Column(horizontalAlignment = Alignment.End) {
        TextButton({ answer(true) }, Modifier.testTag(LibraryTags.PASSWORD_REMOVE), enabled = ready) {
            Text(stringResource(R.string.password_remove))
        }
        TextButton({ answer(false) }, Modifier.testTag(LibraryTags.PASSWORD_KEEP), enabled = ready) {
            Text(stringResource(R.string.password_keep))
        }
    }
}

/** The line under the field after a password that did not open the file; nothing before that. */
private fun wrongNote(wrong: Boolean): (@Composable () -> Unit)? =
    if (wrong) ({ Text(stringResource(R.string.password_wrong)) }) else null
