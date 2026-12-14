package com.irochi.simplebookreader.app.common

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.SliderState
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.BarStrength
import com.irochi.simplebookreader.domain.reading.Paper
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.TurnEffect

/** Null where the look cannot be chosen, such as a screen shown on its own in a test. */
val LocalThemeChoice = staticCompositionLocalOf<ThemeChoice?> { null }

/** Null where the choice is not kept, such as a screen shown on its own in a test. */
val LocalBarsChoice = staticCompositionLocalOf<BarsChoice?> { null }

/**
 * Whether the bars are on screen and how to change that: the choice the app keeps, or, where
 * there is none, one that lasts as long as the screen.
 */
@Composable
fun barsChoice(): BarsChoice {
    var own by rememberSaveable { mutableStateOf(true) }
    return LocalBarsChoice.current ?: BarsChoice(own) { own = !own }
}

/** Null where pages simply change, such as a screen shown on its own in a test. */
val LocalTurnChoice = staticCompositionLocalOf<TurnChoice?> { null }

/** Null where full screen cannot be chosen, such as a screen shown on its own in a test. */
val LocalFullScreenChoice = staticCompositionLocalOf<FullScreenChoice?> { null }

/** Null where what the pen is kept for cannot be chosen, such as a screen shown on its own in a test. */
val LocalPenChoice = staticCompositionLocalOf<PenChoice?> { null }

/** The look in effect, for the parts that draw pages themselves. */
val LocalPaper = staticCompositionLocalOf { Paper.LIGHT }

/** Gives everything inside it the chosen look. */
@Composable
fun AppTheme(
    choice: ThemeChoice,
    turn: TurnChoice? = null,
    bars: BarsChoice? = null,
    fullScreen: FullScreenChoice? = null,
    content: @Composable () -> Unit,
) {
    val paper = choice.theme.paper(isSystemInDarkTheme())
    MaterialTheme(colorScheme = colorsFor(paper)) {
        CompositionLocalProvider(
            LocalThemeChoice provides choice,
            LocalTurnChoice provides turn,
            LocalBarsChoice provides bars,
            LocalFullScreenChoice provides fullScreen,
            LocalPaper provides paper,
            content = content,
        )
    }
}

internal fun colorsFor(paper: Paper): ColorScheme = when (paper) {
    Paper.LIGHT -> lightColorScheme()
    // Black all through, as the pages themselves are on dark paper. What floats over the screen,
    // a menu or a dialog, keeps the grey it comes with, or its edge could not be told from the page.
    Paper.DARK -> darkColorScheme(
        background = Color.Black,
        surface = Color.Black,
        surfaceDim = Color.Black,
        surfaceContainerLowest = Color.Black,
    )
    Paper.SEPIA -> lightColorScheme(
        background = SEPIA_PAPER,
        surface = SEPIA_PAPER,
        surfaceContainer = SEPIA_SHADE,
        surfaceContainerLow = SEPIA_SHADE,
        surfaceContainerHigh = SEPIA_SHADE,
        onBackground = SEPIA_INK,
        onSurface = SEPIA_INK,
    )
}

/**
 * A PDF page is drawn as dark ink on white paper. This shows it in the chosen look instead: light
 * on dark, or on the warm tone of old paper. Anything drawn on top of the page changes with it.
 */
fun Modifier.paper(paper: Paper): Modifier = when (paper) {
    Paper.LIGHT -> this
    Paper.DARK -> graphicsLayer { colorFilter = ColorFilter.colorMatrix(ColorMatrix(ON_DARK_PAPER)) }
    Paper.SEPIA -> graphicsLayer { colorFilter = ColorFilter.tint(SEPIA_PAPER, BlendMode.Multiply) }
}

/** The top-bar button and menu for choosing the look. It is absent where no choice is offered. */
@Composable
fun ThemeMenu() {
    val choice = LocalThemeChoice.current ?: return
    var open by remember { mutableStateOf(false) }
    var licenses by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.testTag(BookTags.THEME)) {
        Icon(LineIcons.Settings, stringResource(R.string.theme_menu))
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        THEMES.forEach { (theme, label) ->
            MenuChoice(label, checked = choice.theme == theme) {
                open = false
                choice.onChoose(theme)
            }
        }
        TurnChoices { open = false }
        FullScreenSwitch { open = false }
        BarStrengths()
        PenSwitch { open = false }
        HorizontalDivider()
        MenuChoice(R.string.licenses_title) {
            open = false
            licenses = true
        }
    }
    if (licenses) LicensesDialog { licenses = false }
}

/** How pages are turned, for every book. Absent where no choice is offered. */
@Composable
private fun TurnChoices(onChosen: () -> Unit) {
    val choice = LocalTurnChoice.current ?: return
    HorizontalDivider()
    TURNS.forEach { (effect, label) ->
        MenuChoice(label, checked = choice.effect == effect) {
            onChosen()
            choice.onChoose(effect)
        }
    }
}

/** Gives the app the whole screen, or gives the device its bars back. Absent where no choice is offered. */
@Composable
private fun FullScreenSwitch(onChosen: () -> Unit) {
    val choice = LocalFullScreenChoice.current ?: return
    HorizontalDivider()
    MenuChoice(R.string.full_screen, checked = choice.on) {
        onChosen()
        choice.onChoose(!choice.on)
    }
}

/**
 * How strongly the bars floating over a book show, set on a slider: the bars follow it while it
 * is dragged, so the reader sees what is chosen. Absent where no choice is offered.
 */
@Composable
private fun BarStrengths() {
    val choice = LocalBarsChoice.current ?: return
    val faintest = BarStrength(BarStrength.FAINTEST).share
    HorizontalDivider()
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).width(STRENGTH_WIDE.dp)) {
        Text(stringResource(R.string.bar_strength, choice.strength.percent))
        // One handle and one answer for as long as the menu is open: new ones would end a drag under way.
        val handle = remember { SliderState(choice.strength.share, NO_STEPS, faintest..1f) }
        val tell by rememberUpdatedState(choice.onStrength)
        val onChange = remember(handle) {
            { to: Float ->
                handle.value = to
                tell(BarStrength.ofShare(to))
            }
        }
        Slider(handle, onValueChange = onChange, modifier = Modifier.testTag(BookTags.BAR_STRENGTH))
    }
}

private const val STRENGTH_WIDE = 220
private const val NO_STEPS = 0

/** The ways of the pen, each to take up or drop. Absent where no choice is offered. */
@Composable
private fun PenSwitch(onChosen: () -> Unit) {
    val choice = LocalPenChoice.current ?: return
    HorizontalDivider()
    PenHabit.entries.forEach { habit ->
        MenuChoice(habit.label, checked = habit in choice.chosen) {
            onChosen()
            choice.onChoose(habit, habit !in choice.chosen)
        }
    }
}

private val TURNS = listOf(
    TurnEffect.FLIP to R.string.turn_flip,
    TurnEffect.SLIDE to R.string.turn_slide,
    TurnEffect.FADE to R.string.turn_fade,
    TurnEffect.NONE to R.string.turn_none,
)

private val THEMES = listOf(
    ReaderTheme.SYSTEM to R.string.theme_system,
    ReaderTheme.LIGHT to R.string.theme_light,
    ReaderTheme.DARK to R.string.theme_dark,
    ReaderTheme.SEPIA to R.string.theme_sepia,
)

private const val SEPIA_PAPER_ARGB = 0xFFF4ECD8
private const val SEPIA_SHADE_ARGB = 0xFFEADFC6
private const val SEPIA_INK_ARGB = 0xFF3B2F20
private val SEPIA_PAPER = Color(SEPIA_PAPER_ARGB)
private val SEPIA_SHADE = Color(SEPIA_SHADE_ARGB)
private val SEPIA_INK = Color(SEPIA_INK_ARGB)
private const val FULL = 255f

// What a colour of the page becomes on dark paper: light and dark change places, but a colour
// stays the colour it was, so red ink is still red and a yellow highlight still yellow. It is the
// opposite colour with its hue turned half-way round again; each row adds up to -1, which is what
// makes white black and black white. Simply taking the opposite would show yellow as blue.
private const val RED_FROM_RED = 0.574f
private const val RED_FROM_GREEN = -1.430f
private const val RED_FROM_BLUE = -0.144f
private const val GREEN_FROM_RED = -0.426f
private const val GREEN_FROM_GREEN = -0.430f
private const val GREEN_FROM_BLUE = -0.144f
private const val BLUE_FROM_RED = -0.426f
private const val BLUE_FROM_GREEN = -1.430f
private const val BLUE_FROM_BLUE = 0.856f

/** The rule above as a colour filter. Transparency is left alone. */
private val ON_DARK_PAPER = floatArrayOf(
    RED_FROM_RED, RED_FROM_GREEN, RED_FROM_BLUE, 0f, FULL,
    GREEN_FROM_RED, GREEN_FROM_GREEN, GREEN_FROM_BLUE, 0f, FULL,
    BLUE_FROM_RED, BLUE_FROM_GREEN, BLUE_FROM_BLUE, 0f, FULL,
    0f, 0f, 0f, 1f, 0f,
)

/**
 * The colour [argb] is shown as on dark paper, by the same rule as the filter. What is drawn
 * outside the filtered page, like the line under the pen, uses it to look as it will on the page.
 */
fun onDarkPaper(argb: Int): Int {
    val from = Color(argb)
    val rows = ON_DARK_PAPER.toList().chunked(MATRIX_WIDTH).take(COLOR_ROWS)
    val (red, green, blue) = rows.map { row ->
        (row[0] * from.red + row[1] * from.green + row[2] * from.blue + 1f).coerceIn(0f, 1f)
    }
    return Color(red, green, blue, from.alpha).toArgb()
}

private const val MATRIX_WIDTH = 5
private const val COLOR_ROWS = 3
