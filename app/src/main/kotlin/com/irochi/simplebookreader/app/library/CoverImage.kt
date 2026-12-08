package com.irochi.simplebookreader.app.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.irochi.simplebookreader.domain.library.StoredCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shows a book's saved cover image, or the first letter of its title while there is none. */
@Composable
fun CoverImage(cover: StoredCover, title: String, modifier: Modifier = Modifier) {
    val image by produceState<Bitmap?>(null, cover) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(cover.path) }
    }
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceVariant) {
        val saved = image
        if (saved == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(title.take(1), style = MaterialTheme.typography.displayMedium)
            }
        } else {
            Image(saved.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop)
        }
    }
}
