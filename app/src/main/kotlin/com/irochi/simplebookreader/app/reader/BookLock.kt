package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BookBar
import com.irochi.simplebookreader.app.common.BookScaffold
import kotlinx.coroutines.launch

/** Whether a book can be read yet. */
enum class LockState { CHECKING, LOCKED, OPEN }

/** Stands between opening a book and reading it: a book kept protected is read only after its password. */
class BookLock(private val pages: PageSource) {
    var state by mutableStateOf(LockState.CHECKING)
        private set

    /** How many passwords did not open the book. */
    var failed by mutableIntStateOf(0)
        private set

    suspend fun check() {
        state = if (pages.needsPassword()) LockState.LOCKED else LockState.OPEN
    }

    /** A password is being tried right now; a large book takes a moment. */
    var trying by mutableStateOf(false)
        private set

    /** Tries the password; [forGood] also takes the protection off the library's copy. */
    suspend fun tryWith(password: String, forGood: Boolean) {
        // An empty field is not a password; the keyboard's own key can send one.
        if (trying || password.isEmpty()) return
        trying = true
        try {
            if (pages.unlock(password, forGood)) state = LockState.OPEN else failed++
        } finally {
            trying = false
        }
    }
}

/** What is shown in place of a protected book until its password is typed. */
@Composable
fun LockedBook(title: String, lock: BookLock, onClose: () -> Unit) {
    val bar = BookBar(onClose, marked = null, onToggleBookmark = {}, panel = false)
    BookScaffold(bar, panel = {}, options = {}) {
        if (lock.state == LockState.LOCKED) PasswordForm(title, lock)
    }
}

@Composable
private fun PasswordForm(title: String, lock: BookLock) {
    val scope = rememberCoroutineScope()
    // After a wrong password the field starts empty again.
    val typed = remember(lock.failed) { TextFieldState() }
    var forGood by remember { mutableStateOf(false) }
    val open: () -> Unit = { scope.launch { lock.tryWith(typed.text.toString(), forGood) } }
    Column(
        // The form moves up above the keyboard, so the button stays reachable on a small screen.
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.locked_title), style = MaterialTheme.typography.titleLarge)
        // Which book is asking: nothing else on this screen says so.
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.locked_message))
        OutlinedSecureTextField(
            state = typed,
            modifier = Modifier.testTag(ReaderTags.PASSWORD),
            label = { Text(stringResource(R.string.password_field)) },
            isError = lock.failed > 0,
            supportingText = wrongNote(lock.failed > 0),
            // The keyboard's own key opens the book too: on a wide screen held sideways the
            // keyboard can leave the button below what is on screen.
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            onKeyboardAction = { open() },
        )
        RemoveForGood(forGood) { forGood = it }
        Button(
            onClick = open,
            modifier = Modifier.testTag(ReaderTags.PASSWORD_OPEN),
            enabled = typed.text.isNotEmpty() && !lock.trying,
        ) {
            Text(stringResource(R.string.locked_open))
        }
        if (lock.trying) LinearProgressIndicator(Modifier.testTag(ReaderTags.PASSWORD_CHECKING))
    }
}

/** The choice to stop being asked: the library's copy loses its protection once the password opens it. */
@Composable
private fun RemoveForGood(chosen: Boolean, onChoose: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .toggleable(chosen, role = Role.Checkbox, onValueChange = onChoose)
            .testTag(ReaderTags.PASSWORD_REMOVE),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = chosen, onCheckedChange = null)
        Text(stringResource(R.string.locked_remove), Modifier.padding(start = 12.dp))
    }
}

/** The line under the field after a password that did not open the book; nothing before that. */
private fun wrongNote(wrong: Boolean): (@Composable () -> Unit)? =
    if (wrong) ({ Text(stringResource(R.string.password_wrong)) }) else null
