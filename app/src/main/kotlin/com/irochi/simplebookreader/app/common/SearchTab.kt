package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.MOST_MATCHES
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Snippet
import com.irochi.simplebookreader.domain.reading.Spacing
import kotlinx.coroutines.flow.Flow

/** What a search has found so far, and whether it is still looking. */
private data class Found<T>(val hits: List<SearchHit<T>>, val searching: Boolean) {
    /** The search stopped because there were too many matches, not because the book ended. */
    val cutShort: Boolean get() = !searching && hits.size >= MOST_MATCHES
}

/**
 * How a book is searched. Where [choosesSpacing] is true the reader may say whether spaces count;
 * elsewhere the book's engine has only one way.
 */
class BookSearch<T>(val find: (String, Spacing) -> Flow<SearchHit<T>>, val choosesSpacing: Boolean)

/** What the reader asked for: the words, and whether they must be spaced as typed. */
private data class Asked(val words: String, val exactly: Boolean) {
    val spacing: Spacing get() = if (exactly) Spacing.AS_TYPED else Spacing.IGNORED
}

/**
 * Search inside the open book: a field for the words, then every match as it is found with where
 * it is ([place]) and the text around it. Choosing a match calls [onPick].
 */
@Composable
fun <T : Any> SearchTab(search: BookSearch<T>, place: @Composable (T) -> String, onPick: (SearchHit<T>) -> Unit) {
    var words by rememberSaveable { mutableStateOf("") }
    // Words are matched as typed unless the reader says otherwise.
    var exactly by rememberSaveable { mutableStateOf(true) }
    WordsField { words = it }
    if (search.choosesSpacing) ExactChoice(exactly) { exactly = it }
    val asked = Asked(words, exactly)
    val found by produceState(Found<T>(emptyList(), searching = false), asked) {
        val hits = mutableListOf<SearchHit<T>>()
        value = Found(emptyList(), searching = asked.words.isNotBlank())
        if (asked.words.isNotBlank()) {
            search.find(asked.words, asked.spacing).collect { hit ->
                hits += hit
                value = Found(hits.toList(), searching = true)
            }
        }
        value = Found(hits.toList(), searching = false)
    }
    when {
        found.hits.isNotEmpty() -> Matches(found, place, onPick)
        found.searching -> Note(stringResource(R.string.search_running))
        asked.words.isNotBlank() -> Note(stringResource(R.string.search_none))
    }
}

/** Where the words are typed. They are searched for when the reader says so, not at every letter. */
@Composable
private fun WordsField(onAsk: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = typed,
        onValueChange = { typed = it },
        modifier = Modifier.fillMaxWidth().padding(16.dp).testTag(BookTags.SEARCH_FIELD),
        placeholder = { Text(stringResource(R.string.search_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onAsk(typed) }),
        trailingIcon = {
            IconButton(onClick = { onAsk(typed) }) { Icon(Icons.Filled.Search, stringResource(R.string.search_go)) }
        },
    )
}

/** The choice between matching the words as they were typed and finding them however they are spaced. */
@Composable
private fun ExactChoice(exactly: Boolean, onChoose: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = exactly, role = Role.Checkbox, onValueChange = onChoose)
            .padding(horizontal = 16.dp)
            .testTag(BookTags.SEARCH_EXACT),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = exactly, onCheckedChange = null)
        Column(Modifier.padding(start = 12.dp)) {
            Text(stringResource(R.string.search_exact))
            Text(stringResource(R.string.search_exact_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun <T : Any> Matches(
    found: Found<T>,
    place: @Composable (T) -> String,
    onPick: (SearchHit<T>) -> Unit,
) {
    LazyColumn {
        if (found.cutShort) item { Note(stringResource(R.string.search_cut_short, MOST_MATCHES)) }
        items(found.hits) { hit ->
            Column(Modifier.fillMaxWidth().clickable { onPick(hit) }.padding(horizontal = 28.dp, vertical = 10.dp)) {
                Text(place(hit.target), style = MaterialTheme.typography.labelMedium)
                Text(withMatchInBold(hit.snippet), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, Modifier.padding(horizontal = 28.dp, vertical = 12.dp))
}

private fun withMatchInBold(snippet: Snippet) = buildAnnotatedString {
    append(snippet.text.substring(0, snippet.match.start))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
        append(snippet.text.substring(snippet.match.start, snippet.match.end))
    }
    append(snippet.text.substring(snippet.match.end))
}
