package com.irochi.simplebookreader.app.annotate

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.R

/**
 * Stands between the pencil button and annotating a digitally signed book. Saving anything into a
 * signed file makes its signature invalid, so the reader is told first and decides. Once they have
 * agreed they are not asked again while the book stays open; [onAgreed] lets the screen remember
 * that across a turn of the device, and [agreed] brings it back.
 */
class SignatureWarning(private var agreed: Boolean = false, private val onAgreed: () -> Unit = {}) {
    /** Whether the warning is on screen, waiting for an answer. */
    var asking by mutableStateOf(false)
        private set

    /** True when annotating may start at once. Otherwise the warning is shown and the answer decides. */
    fun allows(signed: Boolean): Boolean {
        val free = !signed || agreed
        asking = !free
        return free
    }

    /** The reader wants to annotate although the signature will not survive it. */
    fun agree() {
        agreed = true
        asking = false
        onAgreed()
    }

    /** The reader leaves the book as it is. They are asked again the next time. */
    fun decline() {
        asking = false
    }
}

/** Shows the warning while it is waiting. [onAgreed] runs when the reader chooses to annotate anyway. */
@Composable
fun SignatureQuestion(warning: SignatureWarning, onAgreed: () -> Unit) {
    if (!warning.asking) return
    AlertDialog(
        onDismissRequest = warning::decline,
        title = { Text(stringResource(R.string.signed_title)) },
        text = { Text(stringResource(R.string.signed_message)) },
        confirmButton = {
            val agree = {
                warning.agree()
                onAgreed()
            }
            TextButton(agree, Modifier.testTag(AnnotateTags.SIGNED_CONTINUE)) {
                Text(stringResource(R.string.signed_continue))
            }
        },
        dismissButton = {
            TextButton(warning::decline, Modifier.testTag(AnnotateTags.SIGNED_CANCEL)) {
                Text(stringResource(R.string.signed_cancel))
            }
        },
    )
}
