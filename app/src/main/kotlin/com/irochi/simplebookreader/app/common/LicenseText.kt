package com.irochi.simplebookreader.app.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.irochi.simplebookreader.app.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One licence text that ships with the app: whose work it covers, and the file it is kept in. */
data class LicenseText(val covers: String, val file: String)

/**
 * Every licence text the app must show, in the order it is listed. PDFium brings its own folder
 * of texts, one for each library inside it; [filesIn] lists a folder of the app's files.
 */
fun licenseTexts(filesIn: (String) -> List<String>): List<LicenseText> {
    val pdfium = filesIn(PDFIUM_TEXTS).sorted().map { name ->
        LicenseText("PDFium: " + name.substringBeforeLast('.'), "$PDFIUM_TEXTS/$name")
    }
    return pdfium + OTHER_TEXTS
}

private const val TEXTS = "licenses"
private const val PDFIUM_TEXTS = "$TEXTS/pdfium"
private val OTHER_TEXTS = listOf(
    LicenseText("Readium Kotlin Toolkit", "$TEXTS/readium.txt"),
    LicenseText("jsoup", "$TEXTS/jsoup.txt"),
    LicenseText(
        "AndroidX, Jetpack Compose, Kotlin, kotlinx, Dagger and Hilt, Guava, Timber, Media3, JSpecify, Material icons",
        "$TEXTS/apache-2.0.txt",
    ),
)

/** Shows the licences of the work by others that the app is built on, each with its full text. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesDialog(onClose: () -> Unit) {
    val files = LocalContext.current.assets
    val texts = remember { licenseTexts { folder -> files.list(folder).orEmpty().toList() } }
    var reading by remember { mutableStateOf<LicenseText?>(null) }
    val back = { if (reading == null) onClose() else reading = null }
    Dialog(onDismissRequest = back, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(reading?.covers ?: stringResource(R.string.licenses_title), maxLines = 1) },
                    navigationIcon = {
                        IconButton(back, Modifier.testTag(BookTags.LICENSES_BACK)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.licenses_back))
                        }
                    },
                )
            },
        ) { padding ->
            val shown = reading
            val room = Modifier.padding(padding)
            if (shown == null) LicenseList(texts, room) { reading = it } else FullText(shown, room)
        }
    }
}

@Composable
private fun LicenseList(texts: List<LicenseText>, modifier: Modifier, onRead: (LicenseText) -> Unit) {
    LazyColumn(modifier.fillMaxSize().testTag(BookTags.LICENSES_LIST)) {
        items(texts, key = { it.file }) { text ->
            val row = Modifier.fillMaxWidth().clickable { onRead(text) }.padding(horizontal = 24.dp, vertical = 14.dp)
            Text(text.covers, row)
        }
    }
}

@Composable
private fun FullText(text: LicenseText, modifier: Modifier) {
    val files = LocalContext.current.assets
    val words by produceState("", text) {
        value = withContext(Dispatchers.IO) { files.open(text.file).bufferedReader().use { it.readText() } }
    }
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text(words, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
    }
}
