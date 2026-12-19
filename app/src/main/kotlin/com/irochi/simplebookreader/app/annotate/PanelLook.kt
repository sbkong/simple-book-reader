package com.irochi.simplebookreader.app.annotate

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * The colours of the tool box's panels and of what is slid: those of the app's theme, so that a
 * panel is light, dark or the colour of old paper as everything around it is.
 */
internal class PanelLook(private val colours: ColorScheme) {
    /** What a panel is made of. */
    val panel: Color get() = colours.surfaceContainerHigh

    /** What is written and drawn on it. */
    val ink: Color get() = colours.onSurface

    /** The path a slider's thumb runs along, and the back of a button. */
    val track: Color get() = colours.surfaceVariant

    /** Small marks on a track, lines between rows, and a page dot not shown. */
    val faint: Color get() = colours.outlineVariant

    /** What is switched on or chosen. */
    val on: Color get() = colours.primary

    /** What is switched off. */
    val off: Color get() = colours.outline

    /** The back of a chosen button: the ground a chosen row lies on anywhere in the app. */
    val chosen: Color get() = colours.secondaryContainer

    /** A thumb: white on a light panel, and on a dark one as light as what is written. */
    val knob: Color get() = if (panel.luminance() > HALF) Color.White else ink
}

/** The look for the theme in use. */
@Composable
internal fun panelLook(): PanelLook = PanelLook(MaterialTheme.colorScheme)

private const val HALF = 0.5f
