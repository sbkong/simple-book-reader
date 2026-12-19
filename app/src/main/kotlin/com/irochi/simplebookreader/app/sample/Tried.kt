package com.irochi.simplebookreader.app.sample

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What is chosen on the parts of the sample, for as long as it is open: the same whichever look
 * is shown, so that the two looks are compared on the same choices.
 */
internal class Tried {
    /** Which of the three ways of showing pages is chosen; the first is the one books come with. */
    var view by mutableIntStateOf(1)

    /** Whether the row [at] is the one books come with while another is chosen, and so says that it is. */
    fun saysFirstComes(at: Int): Boolean = at == 0 && view != 0
    var coverAlone by mutableStateOf(true)
    var cropped by mutableStateOf(false)

    /** How strongly the bars show, out of a hundred; they come at a hundred. */
    var strength by mutableIntStateOf(STRENGTH)
    var wholeStrokes by mutableStateOf(true)
    var highlighterOnly by mutableStateOf(false)
    var size by mutableIntStateOf(SIZE)

    /** Which tool of the tool box is in hand. */
    var tool by mutableIntStateOf(0)

    /** Which chapter of the list is being read, and which choice of the menu is in effect. */
    var chapter by mutableIntStateOf(1)
    var order by mutableIntStateOf(0)

    private companion object {
        const val STRENGTH = 70
        const val SIZE = 20
    }
}
