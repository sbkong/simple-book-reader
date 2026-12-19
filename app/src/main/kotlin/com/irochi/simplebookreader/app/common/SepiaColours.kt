package com.irochi.simplebookreader.app.common

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The colours of the look of old paper: warm all through. Not only the paper and what is written
 * on it, but what is chosen, switched on or can be touched is a brown that goes with them; left
 * to the theme's own violet, a chosen row lay lilac on the paper.
 */
internal fun sepiaColours(): ColorScheme = lightColorScheme(
    primary = Color(ACCENT),
    onPrimary = Color.White,
    primaryContainer = Color(ACCENT_GROUND),
    onPrimaryContainer = Color(DEEP_INK),
    inversePrimary = Color(ACCENT_ON_DARK),
    secondary = Color(SECOND),
    onSecondary = Color.White,
    secondaryContainer = Color(CHOSEN_GROUND),
    onSecondaryContainer = Color(DEEP_INK),
    tertiary = Color(THIRD),
    onTertiary = Color.White,
    tertiaryContainer = Color(THIRD_GROUND),
    onTertiaryContainer = Color(THIRD_INK),
    background = SEPIA_PAPER,
    onBackground = Color(INK),
    surface = SEPIA_PAPER,
    onSurface = Color(INK),
    surfaceVariant = Color(TRACK),
    onSurfaceVariant = Color(SOFT_INK),
    surfaceTint = Color(ACCENT),
    inverseSurface = Color(INK),
    inverseOnSurface = SEPIA_PAPER,
    outline = Color(LINE),
    outlineVariant = Color(FAINT_LINE),
    surfaceBright = SEPIA_PAPER,
    surfaceDim = Color(DIM),
    surfaceContainerLowest = Color(LIGHTEST),
    surfaceContainerLow = Color(SHADE),
    surfaceContainer = Color(SHADE),
    surfaceContainerHigh = Color(SHADE),
    surfaceContainerHighest = Color(DEEPEST_SHADE),
)

private const val PAPER = 0xFFF4ECD8

/** The paper itself, which a page of a book is tinted with as well. */
internal val SEPIA_PAPER = Color(PAPER)

private const val INK = 0xFF3B2F20
private const val DEEP_INK = 0xFF2E2114
private const val SOFT_INK = 0xFF5A4C3A

/** What is switched on, and what can be touched: a brown dark enough to be read as words on the paper. */
private const val ACCENT = 0xFF7F4F24
private const val ACCENT_GROUND = 0xFFE6CFA8
private const val ACCENT_ON_DARK = 0xFFE3BD8A
private const val SECOND = 0xFF6B5B45

/** The ground a chosen row lies on: darker than a panel, which is itself a shade darker than the paper. */
private const val CHOSEN_GROUND = 0xFFDBC59B
private const val THIRD = 0xFF5F6B3A
private const val THIRD_GROUND = 0xFFDDE2B4
private const val THIRD_INK = 0xFF1F2607

/** What floats over the paper or stands beside it: a panel, a plate of buttons. */
private const val SHADE = 0xFFEADFC6
private const val DEEPEST_SHADE = 0xFFE2D5B8
private const val LIGHTEST = 0xFFFAF4E4
private const val DIM = 0xFFE0D6BE
private const val TRACK = 0xFFE3D7BC
private const val LINE = 0xFF8C7B64
private const val FAINT_LINE = 0xFFD2C4A6
