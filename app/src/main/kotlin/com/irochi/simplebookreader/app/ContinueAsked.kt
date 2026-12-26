package com.irochi.simplebookreader.app

import com.irochi.simplebookreader.app.common.appearing
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.domain.library.OpenTab

/**
 * Asked over the library when the app starts and a book was being read: whether to go on with
 * [book]. Touching outside the question, or going back, is staying at the library. Nothing is
 * asked where no book is offered.
 */
@Composable
internal fun ContinueAsked(book: OpenTab?, onGoOn: () -> Unit, onStay: () -> Unit) {
    val title = book?.title ?: return
    AlertDialog(
        onDismissRequest = onStay,
        modifier = Modifier.appearing().testTag(BookTags.CONTINUE_ASKED),
        title = { Text(stringResource(R.string.continue_title)) },
        text = { Text(title) },
        confirmButton = { TextButton(onGoOn) { Text(stringResource(R.string.continue_yes)) } },
        dismissButton = { TextButton(onStay) { Text(stringResource(R.string.continue_no)) } },
    )
}
