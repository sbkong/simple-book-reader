package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.annotation.FavoritePen
import com.irochi.simplebookreader.domain.annotation.PenKind

/** The kinds to choose among, the one in use, and the setting, which says how each is coloured. */
internal class Kinds(val all: List<PenKind>, val inUse: PenKind, val setting: Setting)

/** A row of pens standing side by side, each in its own colour; the one in use stands a little taller. */
@Composable
internal fun KindRow(kinds: Kinds, onChoose: (PenKind) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        kinds.all.forEach { kind ->
            val color = Color(kinds.setting.pens.nibOf(kind).color.argb)
            PenPicture(PenShown(kind, color, kind == kinds.inUse)) { onChoose(kind) }
        }
    }
}

/** A pen to show: its kind, its colour, and whether it is the one in use. */
internal class PenShown(val kind: PenKind, val color: Color, val inUse: Boolean)

@Composable
internal fun PenPicture(pen: PenShown, onChoose: () -> Unit) {
    val name = stringResource(KIND_NAMES.getValue(pen.kind))
    Box(
        Modifier
            .offset(y = if (pen.inUse) 0.dp else SUNK.dp)
            .alpha(if (pen.inUse) 1f else RESTING)
            .clickable(onClick = onChoose)
            .testTag(AnnotateTags.kind(pen.kind))
            .semantics {
                contentDescription = name
                selected = pen.inUse
            },
    ) { ToolGlyph(pen.kind.picture, pen.color, Modifier.size(PEN_WIDTH.dp, PEN_HEIGHT.dp)) }
}

/** The pens the reader kept. Touching one takes it up; the small cross under it lets it go. */
@Composable
internal fun FavoritePens(setting: Setting) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        if (setting.pens.more.favorites.isEmpty()) {
            Text(stringResource(R.string.pen_no_favorites), Modifier.padding(vertical = 24.dp))
        }
        setting.pens.more.favorites.forEach { pen -> FavoritePenItem(pen, setting) }
    }
}

@Composable
private fun FavoritePenItem(pen: FavoritePen, setting: Setting) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PenPicture(PenShown(pen.kind, Color(pen.nib.color.argb), inUse = true)) { setting.takeUp(pen) }
        IconButton({ setting.set(setting.pens.more.dropping(pen)) }, Modifier.size(DROP.dp)) {
            Icon(Icons.Filled.Close, stringResource(R.string.pen_favorite_drop))
        }
    }
}

private val KIND_NAMES = mapOf(
    PenKind.PEN to R.string.kind_fountain,
    PenKind.CALLIGRAPHY to R.string.kind_calligraphy,
    PenKind.BALLPOINT to R.string.kind_ballpoint,
    PenKind.PENCIL to R.string.kind_pencil,
    PenKind.BRUSH to R.string.kind_brush,
    PenKind.HIGHLIGHTER to R.string.kind_highlighter,
    PenKind.MARKER to R.string.kind_marker,
    PenKind.TAPE to R.string.tool_tape,
)

private const val PEN_WIDTH = 44
private const val PEN_HEIGHT = 88
private const val SUNK = 14
private const val RESTING = 0.75f
private const val DROP = 28
