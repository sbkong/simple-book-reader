package com.irochi.simplebookreader.app.annotate

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/**
 * The colours of the tool box and its panels: plain and nearly white by day, dark grey by night,
 * with one blue for whatever is switched on or chosen.
 */
internal class PanelLook(
    /** What a panel is made of. */
    val panel: Color,
    /** What is written and drawn on it. */
    val ink: Color,
    /** The path a slider's thumb runs along, and the back of a button. */
    val track: Color,
    /** Small marks on a track, lines between rows, and a page dot not shown. */
    val faint: Color,
    /** What is switched on or chosen. */
    val on: Color,
    /** A switch that is off. */
    val off: Color,
) {
    /** The back of the tool in hand, and of a chosen button: a little stronger than a track. */
    val chosen: Color get() = lerp(track, ink, STRONGER)

    /** A thumb: white by day, and by night as light as what is written. */
    val knob: Color get() = if (panel.luminance() > HALF) Color.White else ink
}

/** The look for the theme in use: dark when the page around the tools is dark. */
@Composable
internal fun panelLook(): PanelLook = if (MaterialTheme.colorScheme.background.luminance() < HALF) NIGHT else DAY

private val DAY = PanelLook(
    panel = Color(DAY_PANEL),
    ink = Color(DAY_INK),
    track = Color(DAY_TRACK),
    faint = Color(DAY_FAINT),
    on = Color(DAY_ON),
    off = Color(DAY_OFF),
)

private val NIGHT = PanelLook(
    panel = Color(NIGHT_PANEL),
    ink = Color(NIGHT_INK),
    track = Color(NIGHT_TRACK),
    faint = Color(NIGHT_FAINT),
    on = Color(NIGHT_ON),
    off = Color(NIGHT_OFF),
)

private const val HALF = 0.5f
private const val STRONGER = 0.09f
private const val DAY_PANEL = 0xFFFCFCFF
private const val DAY_INK = 0xFF252525
private const val DAY_TRACK = 0xFFF0F0F2
private const val DAY_FAINT = 0xFFC9C9CE
private const val DAY_ON = 0xFF387AFF
private const val DAY_OFF = 0xFFA6A6AB
private const val NIGHT_PANEL = 0xFF252528
private const val NIGHT_INK = 0xFFFAFAFA
private const val NIGHT_TRACK = 0xFF3A3A3E
private const val NIGHT_FAINT = 0xFF6A6A70
private const val NIGHT_ON = 0xFF3E91FF
private const val NIGHT_OFF = 0xFF5C5C62
