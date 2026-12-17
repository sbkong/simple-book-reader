package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.BoxSideChoice
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.app.common.PlacesChoice
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.reading.PanelPlace
import kotlin.math.roundToInt

/** What can be placed: the tool box, where its side can be chosen, and the panels, where those can. */
internal class Placing(val box: BoxSideChoice?, val panels: PlacesChoice?) {
    val any: Boolean get() = box != null || panels != null
}

/**
 * Where things stand on the screen: the tool box while annotating, the list of a book's places,
 * and the choices in these settings. The two panels are also made larger or smaller here.
 */
@Composable
internal fun PlaceChoices(placing: Placing) {
    placing.box?.let { box ->
        Heading(R.string.places_tool_box)
        SideRows(box.side, box.onChoose)
    }
    placing.panels?.let { choice ->
        val now = choice.places
        if (placing.box != null) HorizontalDivider()
        PanelChoices(R.string.places_list, "list", now.list) { choice.onChoose(now.copy(list = it)) }
        HorizontalDivider()
        PanelChoices(R.string.places_settings, "settings", now.settings) { choice.onChoose(now.copy(settings = it)) }
    }
}

/** One panel: the side it stands at, and how large it is there. */
@Composable
private fun PanelChoices(name: Int, tag: String, place: PanelPlace, onPlace: (PanelPlace) -> Unit) {
    Heading(name)
    SideRows(place.side) { onPlace(place.at(it)) }
    // The handle follows the finger; the panel is made that large once the finger lets go.
    val sizes = PanelPlace.SMALLEST.toFloat()..PanelPlace.LARGEST.toFloat()
    val handle = remember(place.size) { SliderState(place.size.toFloat(), NO_STEPS, sizes) }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp)) {
        Text(stringResource(R.string.places_size, handle.value.roundToInt()))
        Slider(
            state = handle,
            onValueChange = { handle.value = it },
            onValueChangeFinished = { onPlace(place.sized(handle.value.roundToInt())) },
            modifier = Modifier.testTag(BookTags.PLACE_SIZE + tag),
        )
    }
}

/** The four sides of the screen, the one chosen ticked. */
@Composable
private fun SideRows(chosen: BoxSide, onChoose: (BoxSide) -> Unit) {
    SIDES.forEach { (side, name) -> MenuChoice(name, checked = side == chosen) { onChoose(side) } }
}

/** What the choices under it place. */
@Composable
private fun Heading(name: Int) {
    Text(
        stringResource(name),
        Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

private const val NO_STEPS = 0

private val SIDES = listOf(
    BoxSide.LEFT to R.string.side_left,
    BoxSide.RIGHT to R.string.side_right,
    BoxSide.TOP to R.string.side_top,
    BoxSide.BOTTOM to R.string.side_bottom,
)
