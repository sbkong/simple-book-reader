package com.simplebookreader.app.reader

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.simplebookreader.app.R
import com.simplebookreader.domain.reading.PageFit
import com.simplebookreader.domain.reading.PageTurnDirection
import com.simplebookreader.domain.reading.ReadingLayout
import com.simplebookreader.domain.reading.ViewMode

/** The top-bar button and menu where the reader picks how the book is laid out. */
@Composable
fun ViewOptionsMenu(layout: ReadingLayout, choices: ViewChoices) {
    var open by remember { mutableStateOf(false) }
    val pick: (() -> Unit) -> Unit = { action ->
        action()
        open = false
    }
    val mode = layout.mode
    val coverAlone = (mode as? ViewMode.Spread)?.coverAlone
    IconButton(onClick = { open = true }, modifier = Modifier.testTag(ReaderTags.VIEW_OPTIONS)) {
        Icon(Icons.Filled.MoreVert, stringResource(R.string.reader_view_options))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        Option(R.string.view_single, checked = mode == ViewMode.SinglePage) {
            pick { choices.show(ViewMode.SinglePage) }
        }
        Option(R.string.view_spread, checked = mode is ViewMode.Spread) {
            pick { choices.show(ViewMode.Spread(coverAlone ?: true)) }
        }
        Option(R.string.view_sliding, checked = mode == ViewMode.SlidingSpread) {
            pick { choices.show(ViewMode.SlidingSpread) }
        }
        HorizontalDivider()
        Option(R.string.view_cover_alone, checked = coverAlone == true, enabled = coverAlone != null) {
            pick { choices.show(ViewMode.Spread(coverAlone = coverAlone == false)) }
        }
        Option(R.string.view_right_to_left, checked = layout.direction == PageTurnDirection.RIGHT_TO_LEFT) {
            pick { choices.read(layout.direction.opposite()) }
        }
        Option(R.string.view_crop_margins, checked = layout.cropMargins) {
            pick { choices.cropMargins(!layout.cropMargins) }
        }
        HorizontalDivider()
        Option(R.string.view_fit_page, checked = layout.fit == PageFit.WHOLE_PAGE) {
            pick { choices.fit(PageFit.WHOLE_PAGE) }
        }
        Option(R.string.view_fit_width, checked = layout.fit == PageFit.WIDTH) {
            pick { choices.fit(PageFit.WIDTH) }
        }
    }
}

@Composable
private fun Option(@StringRes label: Int, checked: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        onClick = onClick,
        enabled = enabled,
        leadingIcon = { if (checked) Icon(Icons.Filled.Check, contentDescription = null) },
    )
}

private fun PageTurnDirection.opposite(): PageTurnDirection =
    if (this == PageTurnDirection.LEFT_TO_RIGHT) PageTurnDirection.RIGHT_TO_LEFT else PageTurnDirection.LEFT_TO_RIGHT
