package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.FoundAmong
import com.irochi.simplebookreader.domain.reading.MOST_MATCHES
import com.irochi.simplebookreader.domain.reading.SearchHit
import com.irochi.simplebookreader.domain.reading.Snippet
import kotlinx.coroutines.flow.Flow

/** What a search has found so far, and whether it is still looking. */
private data class Found<T>(val hits: List<SearchHit<T>>, val searching: Boolean) {
    /** The search stopped because there were too many matches, not because the book ended. */
    val cutShort: Boolean get() = !searching && hits.size >= MOST_MATCHES
}

/**
 * Search inside the open book: a field for the words, then every match as it is found with where
 * it is ([place]) and the text around it. Choosing a match calls [onPick] with it and the
 * others found so far, so the reader can step on from it.
 */
@Composable
fun <T : Any> SearchTab(
    find: (String) -> Flow<SearchHit<T>>,
    place: @Composable (T) -> String,
    onPick: (FoundAmong<T>) -> Unit,
) {
    var words by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    // The keyboard would stay up over the page the match is on, so it is put away with the choice.
    val pick: (FoundAmong<T>) -> Unit = { picked ->
        focus.clearFocus()
        keyboard?.hide()
        onPick(picked)
    }
    WordsField { words = it }
    val found by produceState(Found<T>(emptyList(), searching = false), words) {
        val hits = mutableListOf<SearchHit<T>>()
        value = Found(emptyList(), searching = words.isNotBlank())
        if (words.isNotBlank()) {
            find(words).collect { hit ->
                hits += hit
                value = Found(hits.toList(), searching = true)
            }
        }
        value = Found(hits.toList(), searching = false)
    }
    when {
        found.hits.isNotEmpty() -> Matches(found, place, pick)
        found.searching -> Note(stringResource(R.string.search_running))
        words.isNotBlank() -> Note(stringResource(R.string.search_none))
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

@Composable
private fun <T : Any> Matches(
    found: Found<T>,
    place: @Composable (T) -> String,
    onPick: (FoundAmong<T>) -> Unit,
) {
    LazyColumn {
        if (found.cutShort) item { Note(stringResource(R.string.search_cut_short, MOST_MATCHES)) }
        itemsIndexed(found.hits) { at, hit ->
            val row = Modifier.fillMaxWidth().clickable { onPick(FoundAmong(found.hits, at)) }
            Column(row.padding(horizontal = 28.dp, vertical = 10.dp)) {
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
