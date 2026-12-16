package com.irochi.simplebookreader.app.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.irochi.simplebookreader.app.R
import com.irochi.simplebookreader.domain.reading.PagesTurned
import com.irochi.simplebookreader.domain.reading.Side
import com.irochi.simplebookreader.domain.reading.TurnEffect
import com.irochi.simplebookreader.domain.reading.Turning
import com.irochi.simplebookreader.domain.reading.lookOf

/**
 * A page of the app's own sample book (the opening of The Nine Cloud Dream, retold in the app's
 * language), shown as the pages of a book are on the paper chosen: black on white, light on dark,
 * or on the tone of old paper. It is no page of any book of the reader's. Its text begins [top]
 * down the page: further down where something floats over the top of it.
 */
@Composable
internal fun SamplePage(number: Int, modifier: Modifier = Modifier, top: Int = SAMPLE_TOP) {
    val paper = Modifier.paper(LocalPaper.current).background(Color.White)
    val within = Modifier.padding(start = 18.dp, end = 18.dp, top = top.dp, bottom = 16.dp)
    Column(modifier.fillMaxSize().then(paper).then(within)) {
        Text(stringResource(R.string.sample_heading, number), color = Color.Black, fontWeight = FontWeight.Bold)
        Text(
            stringResource(sampleTextOf(number)),
            color = Color.Black,
            fontSize = 11.sp,
            lineHeight = 18.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

/** The passage on sample page [number]: the first page has the first, every other the second. */
internal fun sampleTextOf(number: Int): Int = if (number == 1) R.string.sample_text_1 else R.string.sample_text_2

/** The shape of a page standing in the room there is for a sample. */
internal fun Modifier.pageShaped(): Modifier = fillMaxHeight().aspectRatio(PAGE_SHAPE).clipToBounds()

/**
 * A book as it looks with the look chosen: a page on its paper, and floating over it the buttons
 * at the top and the bar at the bottom, as strongly as each is set to show.
 */
@Composable
internal fun BoxScope.LookSample() {
    Box(Modifier.align(Alignment.Center).pageShaped()) {
        // Clear of the buttons at the top, as a book's own page is laid out clear of them.
        SamplePage(1, top = UNDER_THE_BUTTONS)
        Row(Modifier.fillMaxWidth().padding(6.dp)) {
            FloatingButtons { SampleButton(LineIcons.Back) }
            Box(Modifier.weight(1f))
            FloatingButtons {
                SampleButton(LineIcons.Contents)
                SampleButton(LineIcons.Star)
                SampleButton(LineIcons.Settings)
            }
        }
        BottomFloat(stringResource(R.string.sample_place), BookTags.SAMPLE_PLACE) {
            val bar = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
            LinearProgressIndicator({ SAMPLE_READ }, bar)
        }
    }
}

/** A button that only shows how the buttons look; touching it does nothing. */
@Composable
private fun SampleButton(icon: ImageVector) {
    IconButton(onClick = {}, enabled = false) { Icon(icon, contentDescription = null) }
}

/**
 * A page turning to the next by the effect chosen, worked out as a book's own turn is. It turns
 * once whenever an effect is chosen, the one already in effect too, which [asked] counts, and
 * again when the sample is touched.
 */
@Composable
internal fun BoxScope.TurnSample(effect: TurnEffect, asked: Int = 0) {
    val turned = remember { Animatable(0f) }
    var again by remember { mutableIntStateOf(0) }
    var width by remember { mutableIntStateOf(0) }
    LaunchedEffect(effect, again, asked) {
        turned.snapTo(0f)
        turned.animateTo(1f, tween(SAMPLE_TURN_MILLIS))
    }
    val look = { lookOf(Turning(effect, Side.RIGHT, turned.value, PagesTurned(1, 1), forward = Side.RIGHT)) }
    val room = Modifier.align(Alignment.Center).pageShaped().onSizeChanged { width = it.width }
    Box(room.clickable { again++ }.testTag(BookTags.SAMPLE_TURN)) {
        SamplePage(2, Modifier.zIndex(if (look().arrivingOnTop) 1f else 0f).sheet(width) { look().arriving.first() })
        SamplePage(1, Modifier.sheet(width) { look().leaving.first() })
    }
}

private const val SAMPLE_TOP = 16
private const val UNDER_THE_BUTTONS = 58
internal const val PAGE_SHAPE = 0.72f
private const val SAMPLE_READ = 0.25f
private const val SAMPLE_TURN_MILLIS = 700
