package com.irochi.simplebookreader.app

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.app.annotate.Glyph
import com.irochi.simplebookreader.app.annotate.ToolGlyph
import com.irochi.simplebookreader.app.annotate.inkedLike
import com.irochi.simplebookreader.app.common.LineIcons
import com.irochi.simplebookreader.app.common.SvgArt
import com.irochi.simplebookreader.app.common.SvgPaint
import com.irochi.simplebookreader.app.common.SvgTurn
import com.irochi.simplebookreader.app.common.drawArt
import com.irochi.simplebookreader.app.common.iconOf
import com.irochi.simplebookreader.app.common.readSvg
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The pictures kept as SVG files: what is read of a file, and what is drawn of it. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "mdpi")
@RunWith(RobolectricTestRunner::class)
class SvgArtTest {
    @get:Rule
    val compose = createComposeRule()

    private fun read(inside: String, top: String = ""): SvgArt {
        val first = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 12" fill="none" $top>"""
        return readSvg("a test", "$first$inside</svg>".byteInputStream())
    }

    private fun picture(tag: String): Bitmap = compose.onNodeWithTag(tag).captureToImage().asAndroidBitmap()

    private fun dark(color: Int) = Color(color).run { alpha > 0.5f && red < 0.4f && green < 0.4f && blue < 0.4f }

    /** How many of the picture's dots between these bounds are dark. */
    private fun darkIn(picture: Bitmap, across: IntRange, down: IntRange) =
        down.sumOf { y -> across.count { x -> dark(picture.getPixel(x, y)) } }

    @Test
    fun aFileSaysHowLargeItIsAndEveryKindOfShapeIsReadAsAnOutline() {
        val art = read(
            """<path d="M1 2 L3 4" stroke="#000000"/><line x1="1" y1="2" x2="3" y2="4" stroke="#000000"/>
            <polyline points="1,2 3,4 5,6" stroke="#000000"/><circle cx="5" cy="6" r="2" fill="#000000"/>
            <rect x="1" y="2" width="6" height="4" fill="#000000"/>
            <rect x="1" y="2" width="6" height="4" rx="1" fill="#000000"/>""",
        )

        assertEquals(24f, art.wide)
        assertEquals(12f, art.tall)
        assertNull("no ink is said", art.ink)
        assertEquals(
            listOf(
                "M1 2 L3 4",
                "M1.0 2.0 L3.0 4.0",
                "M1,2 L3,4 L5,6",
                "M3.0 6.0 a2.0 2.0 0 1 0 4.0 0 a2.0 2.0 0 1 0 -4.0 0 Z",
                "M1.0 2.0 h6.0 v4.0 h-6.0 v-4.0 Z",
                "M2.0 2.0 h4.0 a1.0 1.0 0 0 1 1.0 1.0 v2.0 a1.0 1.0 0 0 1 -1.0 1.0 " +
                    "h-4.0 a1.0 1.0 0 0 1 -1.0 -1.0 v-2.0 a1.0 1.0 0 0 1 1.0 -1.0 Z",
            ),
            art.parts.map { it.outline },
        )
    }

    @Test
    fun aShapeIsPaintedAsItSaysOrAsWhatItLiesInSaysAndNotAtAllWhenNothingSays() {
        val art = read(
            """<g stroke="#FF0000" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" opacity="0.5">
            <path d="M1 2 L3 4"/><path d="M1 2 L3 4" stroke="#0000FF" stroke-dasharray="2 1" fill="#00FF00"
            fill-opacity="0.4" fill-rule="evenodd" stroke-miterlimit="6"/></g>
            <path d="M1 2 L3 4 L5 6" stroke="#000000"/>""",
        )

        val (handed, own, plain) = art.parts.map { it.look }
        assertNull("the file's first line says nothing is filled", handed.fill)
        assertEquals(Color.Red, (handed.stroke as SvgPaint.Plain).color)
        assertEquals(2f, handed.line.wide)
        assertEquals(StrokeCap.Round, handed.line.cap)
        assertEquals(StrokeJoin.Round, handed.line.join)
        assertEquals("as faint as the group", 0.5f, handed.strokeFaint)
        assertEquals(Color.Blue, (own.stroke as SvgPaint.Plain).color)
        assertEquals(Color.Green, (own.fill as SvgPaint.Plain).color)
        assertEquals(0.2f, own.fillFaint, 0.001f)
        assertEquals(listOf(2f, 1f), own.line.dashes)
        assertEquals(6f, own.line.miter)
        assertTrue(own.evenOdd)
        assertEquals("unless it says: a thin line with square ends and sharp corners", 1f, plain.line.wide)
        assertEquals(StrokeCap.Butt, plain.line.cap)
        assertEquals(StrokeJoin.Miter, plain.line.join)
        assertEquals(1f, plain.strokeFaint)
        assertFalse(plain.evenOdd)
    }

    @Test
    fun aGroupTurnsMovesAndScalesWhatIsInItAndAGroupInsideItDoesSoAfterIt() {
        val art = read(
            """<g transform="rotate(45 12 6)"><g transform="translate(2, 3) scale(0.5)"><path d="M0 0 L1 1" stroke="#000000"/>
            </g></g><g transform="rotate(90) translate(4) scale(2 3)"><path d="M0 0 L1 1" stroke="#000000"/></g>""",
        )

        val (rotate, move, scale) = art.parts[0].turns
        assertEquals(45f, (rotate as SvgTurn.Rotate).degrees)
        assertEquals(Offset(12f, 6f), rotate.about)
        assertEquals(Offset(2f, 3f), (move as SvgTurn.Move).by)
        assertEquals(0.5f, (scale as SvgTurn.Scale).across)
        assertEquals("one number scales both ways", 0.5f, scale.down)
        val (about, across, both) = art.parts[1].turns
        assertEquals("about the corner unless it says where", Offset.Zero, (about as SvgTurn.Rotate).about)
        assertEquals(Offset(4f, 0f), (across as SvgTurn.Move).by)
        assertEquals(3f, (both as SvgTurn.Scale).down)
    }

    @Test
    fun aGradientIsReadWithItsStopsWhereverInTheFileItIsAndAShapeNamesIt() {
        val art = read(
            """<defs><linearGradient id="g"><stop offset="0%" stop-color="#FF0000"/>
            <stop offset="0.5" stop-color="#0000FF" stop-opacity="0.5"/></linearGradient></defs>
            <linearGradient id="u" x1="0" y1="3" x2="0" y2="9" gradientUnits="userSpaceOnUse">
            <stop offset="1" stop-color="#00FF00"/></linearGradient>
            <path d="M0 0 H4 V4 Z" fill="url(#g)"/><path d="M0 0 H4 V4 Z" fill="url(#u)"/>""",
            top = """data-ink="#FF0000"""",
        )

        val boxed = art.parts[0].look.fill as SvgPaint.Graded
        assertTrue("across the shape itself, from its left to its right", boxed.boxed)
        assertEquals(Offset(0f, 0f) to Offset(1f, 0f), boxed.from to boxed.to)
        assertEquals(listOf(0f to Color.Red, 0.5f to Color.Blue.copy(alpha = 0.5f)), boxed.stops)
        val placed = art.parts[1].look.fill as SvgPaint.Graded
        assertFalse(placed.boxed)
        assertEquals(Offset(0f, 3f) to Offset(0f, 9f), placed.from to placed.to)
        assertEquals("the ink the file says it is drawn in", Color.Red, art.ink)
    }

    @Test
    fun whatCannotBeDrawnIsAnErrorThatNamesTheFileAndShadowsArePassedBy() {
        assertTrue(read("""<filter id="f"><feDropShadow dx="0"/></filter>""").parts.isEmpty())

        val text = assertThrows(IllegalStateException::class.java) { read("<text>a</text>") }
        assertEquals("a test: <text> cannot be drawn", text.message)
        val unnamed = """<path d="M0 0" fill="url(#none)"/>"""
        val gradient = assertThrows(IllegalStateException::class.java) { read(unnamed) }
        assertEquals("a test: no gradient url(#none)", gradient.message)
        assertThrows(IllegalStateException::class.java) { read("""<g transform="skewX(3)"/>""") }
        assertThrows(IllegalArgumentException::class.java) { read("""<path d="M0 0" fill="red"/>""") }
        assertThrows(IllegalStateException::class.java) { readSvg("bare", "<svg/>".byteInputStream()) }
        assertThrows(IllegalArgumentException::class.java) { SvgArt.named("no such picture") }
    }

    @Test
    fun aPenOnAButtonPointsDownToTheLeftAsItsFileTurnsIt() {
        compose.setContent {
            Box(Modifier.size(48.dp).background(Color.White).testTag("pen")) {
                ToolGlyph(Glyph.PEN, Color(0xFFF57C00), Modifier.size(48.dp), tint = Color.Black)
            }
        }

        val pen = picture("pen")

        assertTrue("its tip is at the lower left", darkIn(pen, 6..16, 32..42) > 8)
        assertEquals("and nothing at the lower right", 0, darkIn(pen, 32..47, 32..47))
        assertEquals("nor at the upper left", 0, darkIn(pen, 0..12, 0..12))
    }

    @Test
    fun aPictureIsDrawnInTheMiddleOfARoomOfAnotherShapeAsLargeAsItFits() {
        val line = read("""<line x1="0" y1="6" x2="24" y2="6" stroke="#000000" stroke-width="2"/>""")
        compose.setContent {
            Canvas(Modifier.size(48.dp, 48.dp).background(Color.White).testTag("room")) { drawArt(line) }
        }

        val room = picture("room")

        assertTrue("across the whole width, twice as thick", darkIn(room, 0..47, 22..25) > 180)
        assertEquals("and nothing above the picture's own room", 0, darkIn(room, 0..47, 0..11))
    }

    @Test
    fun everyIconIsReadFromItsFileAndDrawsSomething() {
        val icons = listOf(
            LineIcons.Close, LineIcons.Pin, LineIcons.Check, LineIcons.Add, LineIcons.Back, LineIcons.Before,
            LineIcons.Next, LineIcons.Home, LineIcons.Search, LineIcons.Edit, LineIcons.Delete, LineIcons.Contents,
            LineIcons.Pages, LineIcons.More, LineIcons.Bookmark, LineIcons.BookmarkMarked, LineIcons.Lock,
            LineIcons.LockOpen, LineIcons.Export, LineIcons.Settings,
        )
        compose.setContent {
            Column(Modifier.background(Color.White)) {
                // A few to a row, so that every one of them is on the screen.
                icons.withIndex().chunked(8).forEach { some ->
                    Row {
                        some.forEach { (index, icon) -> Icon(icon, null, Modifier.testTag("icon-$index"), Color.Black) }
                    }
                }
            }
        }

        val drawn = icons.indices.map { picture("icon-$it") }

        drawn.forEachIndexed { index, icon ->
            assertEquals(24, icon.width)
            assertTrue("${icons[index].name} draws something", darkIn(icon, 0..23, 0..23) > 8)
        }
        val marked = darkIn(drawn[15], 0..23, 0..23)
        assertTrue("a bookmark that is marked is filled", marked > 2 * darkIn(drawn[14], 0..23, 0..23))
    }

    @Test
    fun anIconIsTurnedMovedAndScaledAsItsFileSays() {
        val turned = read(
            """<g transform="translate(12 0) scale(2) rotate(90 0 0)">
            <line x1="0" y1="0" x2="5" y2="0" stroke="#000000" stroke-width="2"/></g>""",
        )
        compose.setContent {
            Box(Modifier.background(Color.White)) {
                Icon(iconOf(turned, "turned"), null, Modifier.testTag("turned"), Color.Black)
            }
        }

        val icon = picture("turned")

        assertEquals("as large as its file says", 24 to 12, icon.width to icon.height)
        assertTrue("the line runs down the middle, twice as long and as thick", darkIn(icon, 10..13, 0..9) > 30)
        assertEquals("and not along the top, where it is written", 0, darkIn(icon, 0..8, 0..11))
    }

    @Test
    fun aPictureInAnExampleInkIsDrawnInAnotherInkShadeForShade() {
        val purple = Color(0xFF8B5CF6)
        val orange = inkedLike(purple, Color(0xFFF57C00))

        assertEquals(Color(0xFFF57C00), orange(purple))
        val darker = orange(Color(0xFF6644B6))
        assertTrue("a darker shade of the example is as much darker: $darker", darker.red in 0.69f..0.72f)
        assertTrue(darker.green < 0.37f && darker.blue < 0.01f)
        val lighter = orange(Color(0xFFAD8CF8))
        assertTrue("and a lighter one as much lighter: $lighter", lighter.green in 0.62f..0.66f && lighter.red > 0.96f)
        assertEquals("what is no shade of the example stays", Color(0xFFB4AEC6), orange(Color(0xFFB4AEC6)))
        assertEquals(Color.White, orange(Color.White))
        assertEquals("nor does what is all but white", Color(0xFFF6F3FC), orange(Color(0xFFF6F3FC)))
        assertEquals("as faint as it was", 0.5f, orange(purple.copy(alpha = 0.5f)).alpha, 0.01f)
    }
}
