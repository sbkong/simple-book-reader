package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.Motion
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.barStrength
import com.irochi.simplebookreader.app.common.floatShadow
import com.irochi.simplebookreader.app.common.showingMoreToScroll

/**
 * The tool box itself: a round-ended plate floating over the page, as the book's own buttons do,
 * no wider than its tools need. They lie in a row, or stand in a column when the box is [upright],
 * and scroll within the plate where the screen is too small for them all.
 */
@Composable
internal fun Island(upright: Boolean, tools: @Composable () -> Unit) {
    val round = RoundedCornerShape(ISLAND_ROUND.dp)
    val strength = barStrength()
    val floating = Modifier.padding(ISLAND_EDGE.dp).floatShadow(round, strength = strength).alpha(strength)
    Surface(
        modifier = floating.testTag(AnnotateTags.TOOL_BOX),
        shape = round,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) { Strip(upright, tools) }
}

/** The tools in a row, or in a column when the box stands [upright]. */
@Composable
private fun Strip(upright: Boolean, tools: @Composable () -> Unit) {
    val scroll = rememberScrollState()
    // Where the screen cuts the tools off, the cut end says that there are more.
    val marked = Modifier.showingMoreToScroll(scroll, upright, MaterialTheme.colorScheme.surfaceContainerHigh)
    if (upright) {
        Column(
            marked.verticalScroll(scroll).padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { tools() }
    } else {
        Row(
            marked.horizontalScroll(scroll).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { tools() }
    }
}

/** A thin line between two groups of tools, across the way they run. */
@Composable
internal fun Between(upright: Boolean) {
    val line = if (upright) Modifier.size(LINE_LONG.dp, 1.dp) else Modifier.size(1.dp, LINE_LONG.dp)
    Box(Modifier.padding(GROUP_GAP.dp).then(line).background(MaterialTheme.colorScheme.outlineVariant))
}

/** How a button on the box looks and what tests and screen readers know it by. */
internal class Look(
    val glyph: Glyph,
    val name: Int,
    val tag: String,
    val chosen: Boolean = false,
    val accent: Color? = null,
    val enabled: Boolean = true,
)

@Composable
internal fun BoxButton(look: Look, onClick: () -> Unit) {
    val name = stringResource(look.name)
    val ink = LocalContentColor.current
    // The tool in hand lies on the ground a chosen row lies on anywhere in the app.
    val ground = MaterialTheme.colorScheme.secondaryContainer
    val wanted = if (look.chosen) ground else ground.copy(alpha = 0f)
    val back by animateColorAsState(wanted, tween(Motion.PICK), label = "tool")
    Box(
        modifier = Modifier
            .size(BUTTON.dp)
            .clip(CircleShape)
            .background(back)
            .clickable(enabled = look.enabled, role = Role.Button, onClick = onClick)
            .alpha(if (look.enabled) 1f else FADED)
            .testTag(look.tag)
            .semantics {
                contentDescription = name
                selected = look.chosen
            },
        contentAlignment = Alignment.Center,
    ) {
        // A dark grey on light and a pale grey on dark, as the pictures are in Samsung Notes: not the full ink.
        ToolGlyph(look.glyph, look.accent, Modifier.size(BOX_GLYPH.dp), tint = ink.copy(alpha = GREYED))
    }
}

@Composable
internal fun PageSteps(actions: ToolbarActions) {
    PlainButton(R.string.annotate_previous_page, null, actions.onPrevious) {
        Icon(LineIcons.Before, null)
    }
    PlainButton(R.string.annotate_next_page, null, actions.onNext) {
        Icon(LineIcons.Next, null)
    }
    PlainButton(R.string.annotate_done, AnnotateTags.DONE, actions.onDone) { Icon(LineIcons.Check, null) }
}

/** A button on the box that is only a picture: turning the page, being done. */
@Composable
internal fun PlainButton(name: Int, tag: String?, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val says = stringResource(name)
    Box(
        modifier = Modifier
            .size(BUTTON.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .then(if (tag == null) Modifier else Modifier.testTag(tag))
            .semantics { contentDescription = says },
        contentAlignment = Alignment.Center,
    ) { picture() }
}

/** A button is as tall as the plates of the book's own buttons, so that the tool box sits in a row with them. */
internal const val BUTTON = 40

/** A tool's picture in the box: large in its button, as in the app the pictures are modelled on. */
private const val BOX_GLYPH = 26
private const val GREYED = 0.72f

/** How far the plate keeps from the edges of the room and from what floats beside it, in dp. */
private const val ISLAND_EDGE = 6
private const val ISLAND_ROUND = 20
private const val LINE_LONG = 22
private const val GROUP_GAP = 4

/** How strongly the tool in hand is marked: a disc of the ink's colour, this much of it. */
private const val FADED = 0.38f
