package com.irochi.simplebookreader.app.library

import com.irochi.simplebookreader.app.common.appearing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R

/**
 * Tells the reader the file they picked is already in the library, and asks whether to add it once
 * more under another name. The name starts as one no book has yet.
 */
@Composable
fun DuplicateDialog(found: DuplicateFound, onAddAs: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember(found) { mutableStateOf(found.suggestedTitle) }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.appearing(),
        title = { Text(stringResource(R.string.duplicate_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.duplicate_message, found.existingTitle))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.testTag(LibraryTags.DUPLICATE_NAME),
                    label = { Text(stringResource(R.string.duplicate_name)) },
                    singleLine = true,
                )
            }
        },
        confirmButton = { TextButton({ onAddAs(name) }) { Text(stringResource(R.string.duplicate_add)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.duplicate_cancel)) } },
    )
}
