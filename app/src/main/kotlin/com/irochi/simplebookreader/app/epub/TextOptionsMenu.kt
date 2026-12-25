package com.irochi.simplebookreader.app.epub

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.FloatMenu
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.domain.reading.EpubFont
import com.irochi.simplebookreader.domain.reading.EpubTypography
import com.irochi.simplebookreader.domain.reading.LineSpacing

/** The top-bar button and menu where the reader sets the text of every EPUB. */
@Composable
fun TextOptionsMenu(typography: EpubTypography, choices: TextChoices) {
    var open by remember { mutableStateOf(false) }
    val pick: (() -> Unit) -> Unit = { action ->
        action()
        open = false
    }
    val label = stringResource(R.string.epub_text_options)
    // The menu is put beside its own button, and unfolds from it.
    Box {
        TextButton(
            onClick = { open = true },
            modifier = Modifier.testTag(EpubTags.TEXT_OPTIONS).semantics { contentDescription = label },
        ) {
            Text(stringResource(R.string.epub_text_button))
        }
        FloatMenu(expanded = open, onDismissRequest = { open = false }) {
            // The size is usually changed several steps at a time, so the menu stays open for it.
            MenuChoice(
                R.string.epub_text_larger,
                enabled = typography.fontSizePercent < EpubTypography.MAX_PERCENT,
                onClick = choices::larger,
            )
            MenuChoice(
                R.string.epub_text_smaller,
                enabled = typography.fontSizePercent > EpubTypography.MIN_PERCENT,
                onClick = choices::smaller,
            )
            HorizontalDivider()
            FONTS.forEach { (font, name) ->
                MenuChoice(name, checked = typography.font == font) { pick { choices.use(font) } }
            }
            HorizontalDivider()
            SPACINGS.forEach { (spacing, name) ->
                MenuChoice(name, checked = typography.lineSpacing == spacing) { pick { choices.use(spacing) } }
            }
        }
    }
}

private val FONTS = listOf(
    EpubFont.PUBLISHER to R.string.epub_font_publisher,
    EpubFont.SERIF to R.string.epub_font_serif,
    EpubFont.SANS_SERIF to R.string.epub_font_sans,
)

private val SPACINGS = listOf(
    LineSpacing.PUBLISHER to R.string.epub_spacing_publisher,
    LineSpacing.NARROW to R.string.epub_spacing_narrow,
    LineSpacing.NORMAL to R.string.epub_spacing_normal,
    LineSpacing.WIDE to R.string.epub_spacing_wide,
)
