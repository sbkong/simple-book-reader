package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.ChoiceGround
import com.irochi.simplebookreader.app.common.DeedRow
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.RowsDivider
import com.irochi.simplebookreader.app.common.SwitchRow
import com.irochi.simplebookreader.app.common.Switched
import com.irochi.simplebookreader.app.common.Tokens

/**
 * The top of a panel: what it is for, in the letters a title has anywhere in the app; anything
 * it offers [beside] that; and at the [far] end anything that goes before the way out, which is
 * the one every window of the app has.
 */
@Composable
internal fun PanelTitle(
    name: Int?,
    onClose: () -> Unit,
    beside: @Composable RowScope.() -> Unit = {},
    far: @Composable RowScope.() -> Unit = {},
) {
    val edges = Modifier.fillMaxWidth().padding(start = Tokens.EDGE.dp, end = 4.dp, top = 6.dp)
    Row(edges.height(Tokens.ROW.dp), verticalAlignment = Alignment.CenterVertically) {
        if (name != null) Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
        beside()
        Box(Modifier.weight(1f))
        far()
        IconButton(onClose, Modifier.testTag(AnnotateTags.SETTINGS_CLOSE)) {
            Icon(LineIcons.Close, stringResource(R.string.settings_close))
        }
    }
}

/** A small round button with a picture on it, on a back of its own or on none. */
@Composable
internal fun RoundButton(
    glyph: Glyph,
    name: Int,
    tag: String,
    back: Color? = null,
    onClick: () -> Unit,
) {
    val says = stringResource(name)
    Box(
        Modifier
            .size(ROUND.dp)
            .clip(CircleShape)
            .background(back ?: Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(tag)
            .semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { ToolGlyph(glyph, tint = panelLook().ink, modifier = Modifier.size(if (back == null) GLYPH.dp else SMALL.dp)) }
}

/** Something that is on or off: the switch every such thing has in the app. */
@Composable
internal fun Choice(name: Int, tag: String, on: Boolean, onChange: (Boolean) -> Unit) =
    SwitchRow(stringResource(name), Switched(on), Modifier.testTag(tag), onChange)

/** One of several ways a tool can work, of which one is chosen. It may carry a small picture. */
internal class Way(
    val name: Int,
    val tag: String,
    val chosen: Boolean,
    val glyph: Glyph? = null,
    val onChoose: () -> Unit,
)

/** The ways to choose among, each a row as in the settings: the chosen one on a filled ground. */
@Composable
internal fun Ways(ways: List<Way>) = ways.forEach { WayRow(it) }

/** One way: its small picture, where it has one, before its name. */
@Composable
private fun WayRow(way: Way) {
    ChoiceGround(way.chosen, Modifier.testTag(way.tag), onClick = way.onChoose) {
        val pictured = Modifier.padding(end = 12.dp).size(GLYPH.dp)
        way.glyph?.let { ToolGlyph(it, tint = LocalContentColor.current, modifier = pictured) }
        Text(stringResource(way.name), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Something done at once and for the whole page, set off from the choices above it by the line that parts groups. */
@Composable
internal fun Deed(name: Int, tag: String, onDo: () -> Unit) {
    RowsDivider()
    DeedRow(stringResource(name), Modifier.testTag(tag), onDo)
}

/** How far what is in a panel keeps from its sides: as far as what is written on a row. */
internal const val PANEL_EDGE = Tokens.EDGE
internal const val PANEL_ROW = Tokens.ROW
private const val ROUND = 28
private const val SMALL = 14
