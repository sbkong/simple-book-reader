package com.irochi.simplebookreader.app.annotate

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import com.irochi.simplebookreader.app.common.ChoiceGround
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.LocalProposedLook
import com.irochi.simplebookreader.app.common.SwitchRow
import com.irochi.simplebookreader.app.common.Switched
import com.irochi.simplebookreader.app.common.Tokens
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.irochi.simplebookreader.app.R

/**
 * The top of a panel: what it is for, anything it offers [beside] that, and at the [far] end
 * anything that goes before the button that closes it.
 */
@Composable
internal fun PanelTitle(
    name: Int?,
    onClose: () -> Unit,
    beside: @Composable RowScope.() -> Unit = {},
    far: @Composable RowScope.() -> Unit = {},
) {
    if (LocalProposedLook.current) return TitleProposed(name, onClose, beside, far)
    val look = panelLook()
    Row(
        Modifier.fillMaxWidth().padding(start = PANEL_EDGE.dp, end = PANEL_EDGE.dp, top = 12.dp).height(TITLE.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (name != null) Text(stringResource(name), color = look.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        beside()
        Box(Modifier.weight(1f))
        far()
        RoundButton(Glyph.CLOSE, R.string.settings_close, AnnotateTags.SETTINGS_CLOSE, look.track, onClose)
    }
}

/** The top of a panel as proposed: the letters of a title anywhere in the app, and the way out every window has. */
@Composable
private fun TitleProposed(
    name: Int?,
    onClose: () -> Unit,
    beside: @Composable RowScope.() -> Unit,
    far: @Composable RowScope.() -> Unit,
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

/** Something that is on or off. */
@Composable
internal fun Choice(name: Int, tag: String, on: Boolean, onChange: (Boolean) -> Unit) {
    // As proposed it is the switch of the settings.
    val proposed = LocalProposedLook.current
    if (proposed) return SwitchRow(stringResource(name), Switched(on), Modifier.testTag(tag), onChange)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = PANEL_ROW.dp)
            .padding(horizontal = PANEL_EDGE.dp, vertical = 6.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(name), Modifier.weight(1f).padding(end = 12.dp), color = panelLook().ink, fontSize = 15.sp)
        OnOff(on)
    }
}

/** A switch: a pill that is blue when on and grey when off, with a white knob that slides across. */
@Composable
private fun OnOff(on: Boolean) {
    val look = panelLook()
    val back by animateColorAsState(if (on) look.on else look.off, label = "switch")
    val across by animateDpAsState(if (on) (SWITCH_WIDE - SWITCH_TALL).dp else 0.dp, label = "knob")
    Box(Modifier.size(SWITCH_WIDE.dp, SWITCH_TALL.dp).clip(CircleShape).background(back)) {
        val knob = Modifier.offset(x = across).padding(2.dp).size((SWITCH_TALL - KNOB_EDGE).dp).clip(CircleShape)
        Box(knob.background(Color.White))
    }
}

/** One of several ways a tool can work, of which one is chosen. It may carry a small picture. */
internal class Way(
    val name: Int,
    val tag: String,
    val chosen: Boolean,
    val glyph: Glyph? = null,
    val onChoose: () -> Unit,
)

@Composable
internal fun Ways(ways: List<Way>) {
    if (LocalProposedLook.current) return ways.forEach { WayProposed(it) }
    val look = panelLook()
    ways.forEach { way ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectable(way.chosen, role = Role.RadioButton, onClick = way.onChoose)
                .heightIn(min = PANEL_ROW.dp)
                .padding(horizontal = PANEL_EDGE.dp)
                .testTag(way.tag),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Round(way.chosen)
            way.glyph?.let { ToolGlyph(it, tint = look.ink, modifier = Modifier.padding(start = 14.dp).size(GLYPH.dp)) }
            Text(stringResource(way.name), Modifier.padding(start = 14.dp), color = look.ink, fontSize = 15.sp)
        }
    }
}

/** A way as proposed: a row to choose, as in the settings, the chosen one filled in; its picture before its name. */
@Composable
private fun WayProposed(way: Way) {
    ChoiceGround(way.chosen, Modifier.testTag(way.tag), onClick = way.onChoose) {
        val pictured = Modifier.padding(end = 12.dp).size(GLYPH.dp)
        way.glyph?.let { ToolGlyph(it, tint = LocalContentColor.current, modifier = pictured) }
        Text(stringResource(way.name), style = MaterialTheme.typography.bodyLarge)
    }
}

/** A radio button: a ring, blue with a blue dot in it when it is the one chosen. */
@Composable
private fun Round(chosen: Boolean) {
    val look = panelLook()
    Canvas(Modifier.size(RADIO.dp)) {
        val ring = if (chosen) look.on else look.off
        drawCircle(ring, size.minDimension / 2 - RING.dp.toPx() / 2, style = Stroke(RING.dp.toPx()))
        if (chosen) drawCircle(look.on, size.minDimension * DOT_OF_RADIO)
    }
}

/** Something done at once and for the whole page, set off from the choices above it by a dotted line. */
@Composable
internal fun Deed(name: Int, tag: String, onDo: () -> Unit) {
    if (LocalProposedLook.current) return DeedProposed(name, tag, onDo)
    val look = panelLook()
    Canvas(Modifier.fillMaxWidth().padding(horizontal = PANEL_EDGE.dp, vertical = 8.dp).height(1.dp)) {
        val dots = PathEffect.dashPathEffect(floatArrayOf(DOTTED.dp.toPx(), DOTTED.dp.toPx()))
        drawLine(look.faint, Offset.Zero, Offset(size.width, 0f), size.height, pathEffect = dots)
    }
    Box(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onDo).heightIn(min = PANEL_ROW.dp).testTag(tag),
        contentAlignment = Alignment.Center,
    ) { Text(stringResource(name), color = look.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold) }
}

/** A deed as proposed: under the line that parts groups anywhere, a button of words across the panel. */
@Composable
private fun DeedProposed(name: Int, tag: String, onDo: () -> Unit) {
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    TextButton(onDo, Modifier.fillMaxWidth().heightIn(min = Tokens.ROW.dp).testTag(tag)) { Text(stringResource(name)) }
}

/** How far a panel's rows keep from its sides. */
internal const val PANEL_EDGE = 24
internal const val PANEL_ROW = 48
private const val TITLE = 40
private const val ROUND = 28
private const val SMALL = 14
private const val SWITCH_WIDE = 34
private const val SWITCH_TALL = 20
private const val KNOB_EDGE = 4
private const val RADIO = 20
private const val RING = 1.5f
private const val DOT_OF_RADIO = 0.27f
private const val DOTTED = 2
