package com.irochi.simplebookreader.app

import androidx.compose.foundation.clickable
import androidx.compose.ui.Modifier
import androidx.compose.material3.Text
import com.irochi.simplebookreader.app.common.LocalOpenBooksChoice
import com.irochi.simplebookreader.app.common.LocalOpenBooksSample
import com.irochi.simplebookreader.app.common.OpenBooksChoice
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.irochi.simplebookreader.app.annotate.AnnotateTags
import com.irochi.simplebookreader.app.annotate.COMES
import com.irochi.simplebookreader.app.common.AppTheme
import com.irochi.simplebookreader.app.common.BarsChoice
import com.irochi.simplebookreader.app.common.BookTags
import com.irochi.simplebookreader.app.common.FullScreenChoice
import com.irochi.simplebookreader.app.common.ThemeChoice
import com.irochi.simplebookreader.app.common.TurnChoice
import com.irochi.simplebookreader.app.reader.LayoutChoice
import com.irochi.simplebookreader.app.reader.LocalLayoutChoice
import com.irochi.simplebookreader.app.reader.LocalLayoutForAll
import com.irochi.simplebookreader.app.reader.ReaderTags
import com.irochi.simplebookreader.app.reader.ViewChoices
import com.irochi.simplebookreader.app.settings.SamplePages
import com.irochi.simplebookreader.app.settings.SettingsScreen
import com.irochi.simplebookreader.app.settings.sampleWords
import com.irochi.simplebookreader.app.settings.titleOf
import com.irochi.simplebookreader.domain.reading.PageTurnDirection
import com.irochi.simplebookreader.domain.reading.QuickItem
import com.irochi.simplebookreader.domain.reading.QuickSettings
import com.irochi.simplebookreader.domain.reading.QuickSettingsKept
import com.irochi.simplebookreader.domain.reading.ReaderTheme
import com.irochi.simplebookreader.domain.reading.ReadingLayout
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.ViewMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.performSemanticsAction
import com.irochi.simplebookreader.app.reader.BookBeingRead
import com.irochi.simplebookreader.app.reader.LocalBookBeingRead
import com.irochi.simplebookreader.app.reader.ReaderState
import com.irochi.simplebookreader.app.settings.Scope
import com.irochi.simplebookreader.app.settings.Scopes
import com.irochi.simplebookreader.domain.PageIndex
import com.irochi.simplebookreader.domain.annotation.BoxSide
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PageAnnotation
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.library.Book
import com.irochi.simplebookreader.domain.library.BookFormat
import com.irochi.simplebookreader.domain.library.BookId
import com.irochi.simplebookreader.domain.library.PageCount
import com.irochi.simplebookreader.domain.reading.PanelPlace
import com.irochi.simplebookreader.domain.reading.PanelPlaces
import com.irochi.simplebookreader.domain.reading.PanelPlacesKept
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The settings on a screen of their own, as on a tablet held on its side: a tab for each kind of
 * setting, and beside the choices the app's sample book, open in the reader itself. What is
 * chosen is seen on that book, and the book is turned and drawn on as any book is.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w1280dp-h800dp-land-mdpi")
@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private var theme by mutableStateOf(ReaderTheme.LIGHT)
    private var effect by mutableStateOf(TurnEffect.SLIDE)
    private var fullScreen by mutableStateOf(false)
    private val menu = KeptForNow()
    private val places = PlacesForNow()
    private var quick: QuickSettings
        get() = menu.kept.value
        set(chosen) {
            menu.kept.value = chosen
        }
    private var layout by mutableStateOf(ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT))
    private val pens = InMemoryPens()
    private var closed = 0

    /** How many pages the sample book has, as it is laid out here. */
    private val last = context.resources.openRawResource(R.raw.sample_book).bufferedReader().readText()
        .let { SamplePages(sampleWords(it)).pageCount.value }

    /** The book being read when the settings are opened from one: it keeps what is chosen for it. */
    private val book = object : ViewChoices {
        override fun show(mode: ViewMode) {
            layout = layout.copy(mode = mode)
        }

        override fun arrange(change: (ReadingLayout) -> ReadingLayout) {
            layout = change(layout)
        }
    }

    /** The layout for books that have none of their own, where the settings are opened from a book. */
    private var default by mutableStateOf(CAME)
    private val everyBook = object : ViewChoices {
        override fun show(mode: ViewMode) {
            default = default.copy(mode = mode)
        }

        override fun arrange(change: (ReadingLayout) -> ReadingLayout) {
            default = change(default)
        }
    }

    /** The book the settings are opened from, when they are opened from one: ten pages, read at the fourth. */
    private val beingRead = Book(BookId("b1"), "Deep Learning", BookFormat.PDF, PageCount(10), addedAt = 1L)
    private val drawnOnIt = PageAnnotation.Ink(
        PageIndex(3),
        Stroke(listOf(PagePoint(0.2f, 0.2f), PagePoint(0.6f, 0.2f)), InkColor(-16777216), 0.01f, PenKind.PEN),
    )
    private val itsPages = FakePages()

    /**
     * Everything that can be chosen is offered, as in the app. With [fromABook] the settings are
     * opened from a book being read; with [forAllBooks] and no book, the layout they change is
     * the one for books that have none of their own.
     */
    private fun showAll(fromABook: Boolean = false, forAllBooks: Boolean = false) {
        compose.setContent {
            val turn = TurnChoice(effect) { effect = it }
            val bars = BarsChoice(shown = true) {}
            AppTheme(ThemeChoice(theme) { theme = it }, turn, bars, FullScreenChoice(fullScreen) { fullScreen = it }) {
                WithPenChoice(pens) {
                    WithQuickChoice(menu) {
                        WithPanelPlaces(places) {
                            // A book comes laid out as all books are; that layout, as the test first has it:
                            // one page at a time, turned from the left.
                            val everyBooks = LayoutChoice(default, everyBook, CAME)
                            val forAll = if (fromABook) everyBooks else LayoutChoice(layout, book, CAME)
                            val laidOut = if (fromABook) LayoutChoice(layout, book, default) else forAll
                            val reading = ReaderState.Reading(beingRead, PageIndex(3), layout, emptyList())
                            val read = BookBeingRead(reading, itsPages) { listOf(drawnOnIt) }.takeIf { fromABook }
                            CompositionLocalProvider(
                                LocalLayoutChoice provides laidOut.takeIf { fromABook || forAllBooks },
                                LocalLayoutForAll provides forAll.takeIf { fromABook || forAllBooks },
                                LocalBookBeingRead provides read,
                            ) { SettingsScreen { closed++ } }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun text(id: Int) = context.getString(id)

    @Test
    fun theRowOfOpenBooksStandsOverTheBookTheChoicesAreSeenOnSoThatPuttingItAwayIsSeen() {
        var rowShown by mutableStateOf(true)
        var touched = 0
        compose.setContent {
            val bars = BarsChoice(shown = true) {}
            AppTheme(ThemeChoice(theme) { theme = it }, null, bars, FullScreenChoice(false) {}) {
                CompositionLocalProvider(
                    LocalOpenBooksChoice provides OpenBooksChoice(rowShown) { rowShown = it },
                    LocalOpenBooksSample provides { Text("the row of open books", Modifier.clickable { touched++ }) },
                ) { SettingsScreen {} }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("the row of open books").assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals("it is there to be looked at: a touch on it does nothing", 0, touched)

        choose(R.string.open_books_row)

        assertFalse("the switch among the choices of the look puts it away", rowShown)
        compose.onNodeWithText("the row of open books").assertDoesNotExist()
    }

    /** Brings on the settings of one scope, where they were opened from a book: "book" or "all". */
    private fun scope(name: String) {
        compose.onNodeWithTag(BookTags.settingsScope(name)).performClick()
        compose.waitForIdle()
    }

    private fun tab(name: String) {
        // There are more tabs than fit in the row: the row scrolls.
        compose.onNodeWithTag(BookTags.settingsTab(name)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun choose(label: Int) {
        compose.onNodeWithText(text(label)).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun page() = compose.onNodeWithTag(ReaderTags.PAGE)

    private fun place() = compose.onNodeWithTag(ReaderTags.PAGE_INDICATOR)

    private fun tapAt(share: Float) {
        page().performTouchInput { click(Offset(width * share, height / 2f)) }
        compose.waitForIdle()
    }

    private fun openMenu() {
        compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).performClick()
        compose.waitForIdle()
    }

    private fun sample(): Bitmap {
        compose.waitForIdle()
        return compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).captureToImage().asAndroidBitmap()
    }

    /** How many of the picture's pixels are nearly white, as paper is. */
    private fun white(picture: Bitmap): Int = (0 until picture.width step 4).sumOf { x ->
        (0 until picture.height step 4).count { y -> android.graphics.Color.green(picture.getPixel(x, y)) > BRIGHT }
    }

    @Test
    fun thereIsATabForEachKindOfSettingAndTheSampleBookStandsBesideThem() {
        showAll()

        listOf("look", "turn", "pen", "quick", "about").forEach {
            compose.onNodeWithTag(BookTags.settingsTab(it)).assertExists()
        }
        compose.onNodeWithTag(BookTags.settingsTab("view")).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.settings_title_default)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.theme_sepia)).assertExists()
        compose.onNodeWithText(text(R.string.turn_slide)).assertDoesNotExist()
        compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).assertIsDisplayed()
        place().assertTextEquals("1 / $last")
        compose.onNodeWithTag(BookTags.THEME).performClick()
        assertEquals("the button for the settings is on the book too, and there it leaves them", 1, closed)
    }

    @Test
    fun aTabIsLeftOutWhereItsChoiceIsNotOffered() {
        compose.setContent { AppTheme(ThemeChoice(ReaderTheme.LIGHT) {}) { SettingsScreen {} } }

        compose.onNodeWithTag(BookTags.settingsTab("look")).assertExists()
        compose.onNodeWithTag(BookTags.settingsTab("about")).assertExists()
        listOf("turn", "pen", "view", "quick").forEach {
            compose.onNodeWithTag(BookTags.settingsTab(it)).assertDoesNotExist()
        }
    }

    @Test
    fun theSampleBookIsTurnedAsABookIsOnByATapOnItsRightBackByOneOnItsLeftAndByDragging() {
        showAll()
        tab("turn")

        tapAt(RIGHT)
        place().assertTextEquals("2-3 / $last")
        tapAt(LEFT)
        place().assertTextEquals("1 / $last")

        page().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        place().assertTextEquals("2-3 / $last")
    }

    @Test
    fun choosingAnEffectTurnsTheSampleBookAPageTheOneInEffectToo() {
        showAll()
        tab("turn")

        choose(R.string.turn_fade)
        assertEquals(TurnEffect.FADE, effect)
        place().assertTextEquals("2-3 / $last")

        choose(R.string.turn_fade)
        place().assertTextEquals("4-5 / $last")
    }

    @Test
    fun aChoiceOfLookShowsOnTheSampleBookAtOnce() {
        showAll()
        compose.waitUntil(WAIT_MILLIS) { white(sample()) > MOSTLY }
        val onWhite = white(sample())

        choose(R.string.theme_dark)

        assertEquals(ReaderTheme.DARK, theme)
        compose.waitUntil(WAIT_MILLIS) { white(sample()) < onWhite / 4 }
    }

    @Test
    fun withOnlyThePenDrawingAFingerTurnsTheSampleBookAndOtherwiseItDraws() {
        showAll()
        tab("pen")
        compose.onNodeWithTag(AnnotateTags.TOGGLE).performClick()
        compose.waitForIdle()

        page().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        place().assertTextEquals("1 / $last")

        choose(R.string.annotate_pen_only)
        assertTrue("it is the reader's own setting that is changed", pens.kept.value.penOnly)
        page().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        place().assertTextEquals("2-3 / $last")
    }

    @Test
    fun everyWayOfThePenIsOfferedWithALineThatSaysWhatItDoes() {
        showAll()
        tab("pen")

        listOf(
            R.string.annotate_pen_only to R.string.habit_pen_only,
            R.string.annotate_pen_starts to R.string.habit_touch_begins,
            R.string.pen_kept to R.string.habit_kept_for_writing,
            R.string.pen_kept_from_back to R.string.habit_kept_from_back,
        ).forEach { (way, said) ->
            compose.onNodeWithText(text(way)).assertExists()
            compose.onNodeWithText(text(said)).assertExists()
        }
        choose(R.string.pen_kept)
        assertFalse(pens.kept.value.penTurns)
    }

    @Test
    fun openedFromABookTheSettingsShowThatBookWhereItIsBeingReadAndSayWhoseTheyAre() {
        showAll(fromABook = true)

        // They begin with what is the book's own, under its name: no tabs, only how it is laid out.
        compose.onNodeWithTag(BookTags.settingsScope("book")).assertIsSelected()
        compose.onNodeWithTag(BookTags.SETTINGS_BOOK).assertIsDisplayed()
        compose.onNodeWithText("Deep Learning").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.view_for_book)).assertExists()
        compose.onNodeWithTag(BookTags.SETTINGS_TABS).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.view_spread)).assertExists()
        place().assertTextEquals("4 / 10")

        tapAt(RIGHT)
        place().assertTextEquals("5 / 10")
        assertFalse("the book's own pages are borrowed, and given back open", itsPages.closed)
    }

    @Test
    fun openedFromABookTheSettingsChangeThatBooksLayoutAndTheBookShownIsLaidOutAsItIs() {
        showAll(fromABook = true)

        choose(R.string.view_spread)
        assertEquals(ViewMode.Spread(coverAlone = true), layout.mode)
        place().assertTextEquals("4-5 / 10")

        choose(R.string.view_right_to_left)
        assertEquals(PageTurnDirection.RIGHT_TO_LEFT, layout.direction)
        tapAt(LEFT)
        place().assertTextEquals("6-7 / 10")
    }

    @Test
    fun aChangeMadeInTheMenuOfTheBookShownIsTheBooksTooAndNothingIsDoneWithItsFileFromThere() {
        showAll(fromABook = true)

        openMenu()
        compose.onNodeWithText(text(R.string.page_edit)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.export_annotated)).assertDoesNotExist()
        // The same choice is among the book's own beside it; the one touched is in the menu over the book shown.
        val amongTheChoices = hasAnyAncestor(hasTestTag(BookTags.SETTINGS_CHOICES))
        compose.onNode(hasText(text(R.string.view_crop_margins)) and !amongTheChoices).performClick()
        compose.waitForIdle()

        assertTrue("the book being read is laid out as the one shown now is", layout.cropMargins)
        assertEquals(ViewMode.SinglePage, layout.mode)
    }

    @Test
    fun openedWhereNoBookIsReadTheSettingsChangeTheLayoutForBooksThatHaveNoneAndShowTheSampleSo() {
        showAll(forAllBooks = true)

        compose.onNodeWithText(text(R.string.settings_title_default)).assertIsDisplayed()
        compose.onNodeWithTag(BookTags.settingsScope("book")).assertDoesNotExist()
        tab("view")
        compose.onNodeWithText(text(R.string.view_for_default)).assertExists()
        place().assertTextEquals("1 / $last")
        tapAt(RIGHT)
        place().assertTextEquals("2 / $last")

        choose(R.string.view_spread)
        assertEquals(ViewMode.Spread(coverAlone = true), layout.mode)
        place().assertTextEquals("2-3 / $last")
    }

    @Test
    fun theToolBoxAndThePanelsArePutWhereTheReaderChoosesAndMadeAsLargeAsTheyChoose() {
        showAll()
        tab("places")
        fun sides(named: Int) = compose.onAllNodesWithText(text(named))

        // Each of the three has the four sides under its name: the tool box, the list, the settings.
        sides(R.string.side_right)[0].performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(BoxSide.RIGHT, pens.kept.value.more.side)

        sides(R.string.side_bottom)[1].performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(PanelPlace(BoxSide.BOTTOM, 360), places.kept.value.list)

        val size = compose.onNodeWithTag(BookTags.PLACE_SIZE + "list").performScrollTo()
        size.performSemanticsAction(SemanticsActions.SetProgress) { check(it(500f)) }
        compose.waitForIdle()
        assertEquals(PanelPlace(BoxSide.BOTTOM, 500), places.kept.value.list)
    }

    @Test
    fun theTabsOfTheListAreMadeIconsWhileTheListIsOutOnTheBookBesideToBeSeenChanging() {
        showAll()
        tab("places")
        val contents = text(R.string.book_contents)
        compose.onNodeWithText(contents).assertExists()

        compose.onNodeWithText(text(R.string.places_list_icons)).performScrollTo().performClick()
        compose.waitForIdle()

        assertTrue(places.kept.value.tabsAsIcons)
        compose.onNodeWithText(contents).assertDoesNotExist()
        // The button that brings the list out is called the same; the tab is the first of the list's row.
        compose.onNode(hasTestTag(BookTags.panelTab(0)) and hasContentDescription(contents)).assertExists()

        compose.onNodeWithText(text(R.string.places_list_icons)).performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse(places.kept.value.tabsAsIcons)
        compose.onNodeWithText(contents).assertExists()
    }

    @Test
    fun theSliderOfAPanelIsCalledByWhatItChangesOfThePanelWhereItStandsAndNoNumberIsWrittenOverIt() {
        showAll()
        tab("places")
        fun named(label: Int) = compose.onAllNodesWithText(text(label)).fetchSemanticsNodes().size

        assertEquals("the list and the settings stand at the left: each is made wider", 2, named(R.string.places_width))
        assertEquals(0, named(R.string.places_height))

        compose.onAllNodesWithText(text(R.string.side_bottom))[1].performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("the list lies along the bottom now, and is made taller", 1, named(R.string.places_height))
        assertEquals(1, named(R.string.places_width))
        // What each slider comes at is marked on it, once it is set otherwise.
        val list = BookTags.PLACE_SIZE + "list"
        compose.onNodeWithTag(list + COMES).assertDoesNotExist()
        val slider = compose.onNodeWithTag(list).performScrollTo()
        slider.performSemanticsAction(SemanticsActions.SetProgress) { check(it(500f)) }
        compose.waitForIdle()
        compose.onNodeWithTag(list + COMES).assertExists()
    }

    /**
     * The rows that say how they come, by what they are called: among several to choose from, the
     * one things come with while another is chosen; of those that are on or off, each that is otherwise.
     */
    private fun marked(): List<String> {
        val said = setOf(R.string.row_default, R.string.row_default_on, R.string.row_default_off).map(::text)
        fun written(node: SemanticsNode) =
            node.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text }
        val saysSo = SemanticsMatcher("says how it comes") { node -> written(node).any { it in said } }
        return compose.onAllNodes(saysSo).fetchSemanticsNodes().map { written(it).first() }
    }

    private fun reset() = compose.onNodeWithTag(BookTags.SETTINGS_RESET)

    @Test
    fun thereAreTwoScopesOnlyWhereABookIsReadThatHasALayoutOfItsOwnToChoose() {
        val own = LayoutChoice(layout, book, CAME)
        val all = LayoutChoice(default, everyBook, CAME)
        val reading = ReaderState.Reading(beingRead, PageIndex(3), layout, emptyList())
        val read = BookBeingRead(reading, itsPages) { emptyList() }

        val two = Scopes(read, own, all)
        assertTrue(two.both)
        assertEquals(Scope.BOOK, two.at(Scope.BOOK))
        assertSame(own, two.layoutAt(Scope.BOOK))
        assertSame(all, two.layoutAt(Scope.ALL))
        assertEquals(beingRead, two.book)
        assertEquals("only the settings: the switch says whose", R.string.theme_menu, titleOf(two))

        val one = Scopes(null, all, all)
        assertFalse(one.both)
        assertEquals("without a book nothing is a book's own", Scope.ALL, one.at(Scope.BOOK))
        assertSame(all, one.layoutAt(Scope.BOOK))
        assertNull(one.book)
        assertEquals(R.string.settings_title_default, titleOf(one))
        assertFalse("nor where the book has no layout to choose", Scopes(read, null, all).both)
    }

    @Test
    fun whereNoBookIsReadWhatIsChosenIsWhatBooksComeWithSoNothingIsTakenBackAndNothingIsMarked() {
        showAll(forAllBooks = true)

        // The test begins with a look and a turn that the app does not come with, and chooses more.
        choose(R.string.theme_dark)
        choose(R.string.full_screen)
        ALL_BUT_ABOUT.forEach { name ->
            tab(name)
            reset().assertDoesNotExist()
            assertEquals("under $name", emptyList<String>(), marked())
        }
        tab("view")
        choose(R.string.view_continuous)
        tab("pen")
        choose(R.string.pen_kept)
        assertEquals(emptyList<String>(), marked())
        reset().assertDoesNotExist()
    }

    @Test
    fun aBooksOwnLayoutIsMarkedWhereItIsNotAsBooksComeAndIsHadSoAgainAllAtOnce() {
        showAll(fromABook = true)
        reset().assertTextEquals(text(R.string.settings_reset))
        reset().assertIsNotEnabled()
        choose(R.string.view_continuous)
        choose(R.string.view_crop_margins)
        choose(R.string.view_fit_width)
        // What books come with says so now that something else is chosen: one page, margins left, the whole page.
        val comes = listOf(R.string.view_single, R.string.view_crop_margins, R.string.view_fit_page).map(::text)
        assertEquals(comes, marked())
        reset().assertIsEnabled()

        reset().performClick()
        compose.waitForIdle()
        assertEquals("as books come", CAME, layout)
        assertEquals(emptyList<String>(), marked())
        reset().assertIsNotEnabled()
    }

    @Test
    fun openedFromABookWhatHoldsForAllBooksIsASideOfItsOwnWithNothingToTakeBackAndNothingMarked() {
        showAll(fromABook = true)
        scope("all")

        compose.onNodeWithTag(BookTags.settingsScope("all")).assertIsSelected()
        compose.onNodeWithTag(BookTags.SETTINGS_BOOK).assertDoesNotExist()
        ALL_BUT_ABOUT.forEach { name ->
            tab(name)
            reset().assertDoesNotExist()
            assertEquals("under $name", emptyList<String>(), marked())
        }
        tab("quick")
        choose(R.string.quick_theme)
        tab("pen")
        choose(R.string.pen_kept)
        assertEquals(0, marked().size)
    }

    @Test
    fun theLayoutChosenForAllBooksFromABookIsNotTheBooksAndTheBookBesideIsShownLaidOutSo() {
        showAll(fromABook = true)
        scope("all")
        tab("view")
        compose.onNodeWithText(text(R.string.view_for_default)).assertExists()

        choose(R.string.view_spread)

        assertEquals(ViewMode.Spread(coverAlone = true), default.mode)
        assertEquals("the book being read keeps its own", ViewMode.SinglePage, layout.mode)
        place().assertTextEquals("4-5 / 10")

        // Back at what is the book's own, the book beside is laid out as the book is: and that
        // is no longer as books come, which is marked and can be taken back.
        scope("book")
        place().assertTextEquals("4 / 10")
        assertEquals(ViewMode.Spread(coverAlone = true), default.mode)
        assertEquals("facing pages are what books come with now", listOf(text(R.string.view_spread)), marked())
        reset().performClick()
        compose.waitForIdle()
        assertEquals(default, layout)
        place().assertTextEquals("4-5 / 10")
    }

    @Test
    fun aLayoutThatDiffersInSeveralWaysIsNeverHalfWrittenIntoTheOtherScopeWhenTheScopeIsChanged() {
        layout = ReadingLayout(ViewMode.Continuous, PageTurnDirection.RIGHT_TO_LEFT, cropMargins = true)
        showAll(fromABook = true)
        val own = layout

        scope("all")
        assertEquals("what books come with is as it was", CAME, default)
        assertEquals(own, layout)
        scope("book")
        assertEquals(CAME, default)
        assertEquals(own, layout)
    }

    @Test
    fun whileThePlacesAreChosenTheListAndTheToolBoxAreOutOnTheBookToBeSeenAndAwayAgainAfterwards() {
        showAll()
        fun out(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        assertFalse("reading, neither is out", out(BookTags.PANEL_PINNED) || out(AnnotateTags.TOOL_BOX))

        tab("places")
        assertTrue("the list stands out beside the book", out(BookTags.PANEL_PINNED))
        assertTrue("and the tool box is out", out(AnnotateTags.TOOL_BOX))

        compose.onAllNodesWithText(text(R.string.side_right))[1].performScrollTo().performClick()
        compose.waitForIdle()
        val list = compose.onNodeWithTag(BookTags.PANEL_PINNED).fetchSemanticsNode().boundsInRoot
        val book = compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).fetchSemanticsNode().boundsInRoot
        assertEquals("the list is seen going to the side chosen", book.right, list.right)
        assertEquals(PanelPlace(BoxSide.RIGHT, 360), places.kept.value.list)

        tab("look")
        assertFalse("put away again as they were", out(BookTags.PANEL_PINNED) || out(AnnotateTags.TOOL_BOX))
    }

    @Test
    fun theChoicesOfTheSettingsStandAtTheSideChosenForThemAsWideAsChosen() {
        showAll()
        val choices = { compose.onNodeWithTag(BookTags.SETTINGS_CHOICES).fetchSemanticsNode().boundsInRoot }
        assertEquals("along the left, 400 across, as they come", 0f to 400f, choices().left to choices().width)
        place().assertTextEquals("1 / $last")
        tapAt(RIGHT)

        places.kept.value = PanelPlaces(settings = PanelPlace(BoxSide.RIGHT, 300))
        compose.waitForIdle()
        assertEquals(980f to 300f, choices().left to choices().width)
        place().assertTextEquals("2-3 / $last")

        places.kept.value = PanelPlaces(settings = PanelPlace(BoxSide.BOTTOM, 300))
        compose.waitForIdle()
        assertEquals("along the bottom, 300 tall", 500f to 300f, choices().top to choices().height)
        assertEquals(1280f, choices().width)

        places.kept.value = PanelPlaces(settings = PanelPlace(BoxSide.TOP, 640))
        compose.waitForIdle()
        assertEquals("no more than most of the room", 0f to 560f, choices().top to choices().height)
    }

    @Test
    fun whatIsPutInTheMenuOfQuickSettingsIsInTheSampleBooksMenuAndWorksThere() {
        showAll()
        tab("quick")
        compose.onNodeWithText(text(R.string.quick_explained)).assertExists()
        openMenu()
        compose.onNodeWithText(text(R.string.view_single)).performClick()
        compose.waitForIdle()

        choose(R.string.quick_view_mode)
        choose(R.string.quick_theme)
        choose(R.string.annotate_pen_only)
        val chosen = QuickSettings.LAYOUT - QuickItem.VIEW_MODE + QuickItem.THEME + QuickItem.PEN_ONLY
        assertEquals(chosen, quick.chosen)

        openMenu()
        compose.onNodeWithText(text(R.string.view_single)).assertDoesNotExist()
        val penOnly = compose.onAllNodesWithText(text(R.string.annotate_pen_only)).fetchSemanticsNodes()
        assertEquals("in the list and in the menu", 2, penOnly.size)
        compose.onNodeWithText(text(R.string.theme_dark)).performClick()
        compose.waitForIdle()
        assertEquals(ReaderTheme.DARK, theme)
        compose.onNodeWithText(text(R.string.theme_dark)).assertDoesNotExist()
    }

    @Test
    fun everySettingPutInTheMenuIsChangedFromItAndTheKindsThatNeedANameHaveOne() {
        quick = QuickSettings(QuickItem.entries.toSet())
        showAll()

        openMenu()
        compose.onNodeWithText(text(R.string.view_cover_alone)).performClick()
        compose.waitForIdle()
        openMenu()
        listOf(R.string.quick_theme, R.string.quick_turn).forEach { compose.onNodeWithText(text(it)).assertExists() }
        compose.onNodeWithText(text(R.string.turn_none)).performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(TurnEffect.NONE, effect)

        openMenu()
        val wholeScreen = compose.onAllNodesWithText(text(R.string.full_screen)).fetchSemanticsNodes()
        assertEquals("among the choices of the look, and in the menu", 2, wholeScreen.size)
        compose.onNodeWithText(text(R.string.annotate_pen_starts)).performScrollTo().performClick()
        compose.waitForIdle()
        assertFalse("the pen no longer begins annotating by touching", pens.kept.value.penStarts)

        openMenu()
        compose.onNodeWithText(text(R.string.view_fit_width)).performScrollTo().performClick()
        compose.waitForIdle()
        openMenu()
        compose.onNodeWithText(text(R.string.view_continuous)).performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(ReaderTags.VIEW_OPTIONS).assertIsDisplayed()
    }

    @Test
    fun atTheEndOfTheSampleBookAnEffectChosenTurnsItBackAPage() {
        showAll()
        tab("turn")
        var turned = 0
        while (!at(place(), "$last / $last") && turned++ < MOST_TURNS) tapAt(RIGHT)
        assertTrue("the last page is on screen", at(place(), "$last / $last"))

        choose(R.string.turn_fade)

        assertFalse("it could not go on, so it went back", at(place(), "$last / $last"))
    }

    /** Whether the label says the reader is at [where], alone or as the last of the pages on screen. */
    private fun at(label: SemanticsNodeInteraction, where: String): Boolean {
        val said = label.fetchSemanticsNode().config.getOrElse(SemanticsProperties.Text) { emptyList() }
            .joinToString("") { it.text }
        return said == where || said.endsWith("-$where")
    }

    @Test
    fun theLicencesAreReadWhereTheSampleBookStandsAndGoingBackBringsTheBookAgain() {
        showAll()
        tab("about")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        compose.onNodeWithText(context.getString(R.string.settings_version, version)).assertExists()

        choose(R.string.licenses_title)
        compose.onNodeWithTag(BookTags.LICENSES_LIST).assertIsDisplayed()
        compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).assertDoesNotExist()
        assertEquals(0, closed)

        compose.onNodeWithTag(BookTags.LICENSES_BACK).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag(BookTags.LICENSES_LIST).assertDoesNotExist()
        compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).assertIsDisplayed()

        choose(R.string.licenses_title)
        tab("look")
        compose.onNodeWithTag(BookTags.SETTINGS_SAMPLE).assertIsDisplayed()
    }

    @Test
    fun theArrowAndTheSampleBooksOwnWayBackBothLeaveTheSettings() {
        showAll()

        compose.onNodeWithTag(BookTags.SETTINGS_CLOSE).performClick()
        assertEquals(1, closed)
        compose.onNodeWithContentDescription(text(R.string.reader_back)).performClick()
        assertEquals(2, closed)
    }

    /** Where the panels stand, kept for as long as the test runs. */
    private class PlacesForNow : PanelPlacesKept {
        val kept = MutableStateFlow(PanelPlaces())

        override fun places(): Flow<PanelPlaces> = kept

        override suspend fun save(places: PanelPlaces) {
            kept.value = places
        }
    }

    /** A menu of quick settings kept for as long as the test runs. */
    private class KeptForNow : QuickSettingsKept {
        val kept = MutableStateFlow(QuickSettings())

        override fun quick(): Flow<QuickSettings> = kept

        override suspend fun save(settings: QuickSettings) {
            kept.value = settings
        }
    }

    private companion object {
        val CAME = ReadingLayout(ViewMode.SinglePage, PageTurnDirection.LEFT_TO_RIGHT)
        const val RIGHT = 0.9f
        const val LEFT = 0.1f
        const val BRIGHT = 235
        const val MOSTLY = 4000
        const val WAIT_MILLIS = 5_000L
        const val MOST_TURNS = 20

        /** Every tab with something to choose under it. */
        val ALL_BUT_ABOUT = listOf("look", "turn", "pen", "view", "quick", "places")
    }
}
