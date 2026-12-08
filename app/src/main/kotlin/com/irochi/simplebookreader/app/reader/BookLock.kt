package com.irochi.simplebookreader.app.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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

    suspend fun tryWith(password: String) {
        if (pages.unlock(password)) state = LockState.OPEN else failed++
    }
}

/** What is shown in place of a protected book until its password is typed. */
@Composable
fun LockedBook(title: String, lock: BookLock, onClose: () -> Unit) {
    BookScaffold(BookBar(title, onClose, marked = null, onToggleBookmark = {}), panel = {}, options = {}) {
        if (lock.state == LockState.LOCKED) PasswordForm(lock)
    }
}

@Composable
private fun PasswordForm(lock: BookLock) {
    val scope = rememberCoroutineScope()
    // After a wrong password the field starts empty again.
    val typed = remember(lock.failed) { TextFieldState() }
    Column(
        // The form moves up above the keyboard, so the button stays reachable on a small screen.
        modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.locked_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.locked_message))
        OutlinedSecureTextField(
            state = typed,
            modifier = Modifier.testTag(ReaderTags.PASSWORD),
            label = { Text(stringResource(R.string.password_field)) },
            isError = lock.failed > 0,
            supportingText = wrongNote(lock.failed > 0),
        )
        Button(
            onClick = { scope.launch { lock.tryWith(typed.text.toString()) } },
            modifier = Modifier.testTag(ReaderTags.PASSWORD_OPEN),
            enabled = typed.text.isNotEmpty(),
        ) {
            Text(stringResource(R.string.locked_open))
        }
    }
}

/** The line under the field after a password that did not open the book; nothing before that. */
private fun wrongNote(wrong: Boolean): (@Composable () -> Unit)? =
    if (wrong) ({ Text(stringResource(R.string.password_wrong)) }) else null
