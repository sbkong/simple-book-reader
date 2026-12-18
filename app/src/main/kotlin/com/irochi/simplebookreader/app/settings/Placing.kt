package com.irochi.simplebookreader.app.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.app.annotate.Numbers
import com.irochi.simplebookreader.app.annotate.SizeSlider
import com.irochi.simplebookreader.app.annotate.Sliding
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.BoxSideChoice
import com.irochi.simplebookreader.app.common.Chosen
import com.irochi.simplebookreader.app.common.markedIf
import com.irochi.simplebookreader.app.common.MenuChoice
import com.irochi.simplebookreader.app.common.PlacesChoice
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.reading.PanelPlace
import com.irochi.simplebookreader.domain.reading.PanelPlaces

/** What can be placed: the tool box, where its side can be chosen, and the panels, where those can. */
internal class Placing(val box: BoxSideChoice?, val panels: PlacesChoice?) {
    val any: Boolean get() = box != null || panels != null

    private val changed: Boolean
        get() = (box != null && box.side != box.comes) || (panels != null && panels.places != PanelPlaces())

    /** Everything placed here stands as it comes again: the tool box at its side, the panels at theirs. */
    val asItComes: AsItComes
        get() = AsItComes(changed) {
            box?.let { it.onChoose(it.comes) }
            panels?.onChoose?.invoke(PanelPlaces())
        }
}

/**
 * Where things stand on the screen: the tool box while annotating, the list of a book's places,
 * and the choices in these settings. The two panels are also made larger or smaller here.
 */
@Composable
internal fun PlaceChoices(placing: Placing) {
    placing.box?.let { box ->
        Heading(R.string.places_tool_box)
        SideRows(box.side, box.comes, box.onChoose)
    }
    placing.panels?.let { choice ->
        val now = choice.places
        if (placing.box != null) HorizontalDivider()
        val list = Placed(R.string.places_list, "list", now.list, PanelPlaces.LIST)
        PanelChoices(list) { choice.onChoose(now.copy(list = it)) }
        HorizontalDivider()
        val settings = Placed(R.string.places_settings, "settings", now.settings, PanelPlaces.SETTINGS)
        PanelChoices(settings) { choice.onChoose(now.copy(settings = it)) }
    }
}

/** A panel to place: what it is called, where it stands, and where it stands as it [comes]. */
private class Placed(val name: Int, val tag: String, val place: PanelPlace, val comes: PanelPlace)

/** One panel: the side it stands at, and how large it is there. */
@Composable
private fun PanelChoices(placed: Placed, onPlace: (PanelPlace) -> Unit) {
    val place = placed.place
    val tag = placed.tag
    Heading(placed.name)
    SideRows(place.side, placed.comes.side) { onPlace(place.at(it)) }
    // The panel is seen growing and shrinking while the thumb is slid.
    val sizes = Numbers(PanelPlace.SMALLEST..PanelPlace.LARGEST, SIZE_STEP, live = true, comes = placed.comes.size)
    val sliding = Sliding(R.string.slider_size, BookTags.PLACE_SIZE + tag, through = sizes)
    val sized = Modifier.fillMaxWidth().markedIf(place.size != placed.comes.size)
    // A panel standing at the left or the right is made wider or narrower; one along the top or the bottom, taller.
    val named = if (place.side.upright) R.string.places_width else R.string.places_height
    Text(stringResource(named), sized.padding(start = 16.dp, end = 16.dp, top = 4.dp))
    SizeSlider(place.size, sliding) { onPlace(place.sized(it)) }
}

/** The four sides of the screen, the one chosen ticked, and marked when it is not the side things come at. */
@Composable
private fun SideRows(chosen: BoxSide, comes: BoxSide, onChoose: (BoxSide) -> Unit) {
    SIDES.forEach { (side, name) ->
        MenuChoice(name, Chosen(side == chosen, changed = side == chosen && side != comes)) { onChoose(side) }
    }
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

private const val SIZE_STEP = 20

private val SIDES = listOf(
    BoxSide.LEFT to R.string.side_left,
    BoxSide.RIGHT to R.string.side_right,
    BoxSide.TOP to R.string.side_top,
    BoxSide.BOTTOM to R.string.side_bottom,
)
