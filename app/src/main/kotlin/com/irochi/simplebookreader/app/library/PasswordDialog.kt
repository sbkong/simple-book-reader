package com.irochi.simplebookreader.app.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R

/**
 * Asks for the password of a protected PDF the reader picked, and says what becomes of it: the
 * library keeps a copy that opens without the password. After a wrong password it asks again.
 */
@Composable
fun PasswordDialog(asked: PasswordAsked, onUnlock: (String) -> Unit, onDismiss: () -> Unit) {
    // A wrong password is a new question, so the field starts empty again.
    val typed = remember(asked) { TextFieldState() }
    AlertDialog(
        onDismissRequest = onDismiss,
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
            }
        },
        confirmButton = {
            val open = { onUnlock(typed.text.toString()) }
            TextButton(open, Modifier.testTag(LibraryTags.PASSWORD_OPEN), enabled = typed.text.isNotEmpty()) {
                Text(stringResource(R.string.password_open))
            }
        },
        dismissButton = {
            TextButton(onDismiss, Modifier.testTag(LibraryTags.PASSWORD_CANCEL)) {
                Text(stringResource(R.string.password_cancel))
            }
        },
    )
}

/** The line under the field after a password that did not open the file; nothing before that. */
private fun wrongNote(wrong: Boolean): (@Composable () -> Unit)? =
    if (wrong) ({ Text(stringResource(R.string.password_wrong)) }) else null
