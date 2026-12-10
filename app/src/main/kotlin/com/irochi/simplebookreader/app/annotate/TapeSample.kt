package com.irochi.simplebookreader.app.annotate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.irochi.simplebookreader.domain.annotation.InkColor
import com.irochi.simplebookreader.domain.annotation.PagePoint
import com.irochi.simplebookreader.domain.annotation.PenKind
import com.irochi.simplebookreader.domain.annotation.Stroke
import com.irochi.simplebookreader.domain.annotation.TapePattern

/** A short length of tape as it is set now, shown at the top of the tape's panel. */
@Composable
internal fun TapeSample(pattern: TapePattern?, color: InkColor) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp)
            .height(SAMPLE_HEIGHT.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .testTag(AnnotateTags.TAPE_SAMPLE),
    ) {
        Canvas(Modifier.fillMaxWidth().height(SAMPLE_HEIGHT.dp)) {
            val along = listOf(Offset(size.width * FROM, size.height / 2), Offset(size.width * TO, size.height / 2))
            drawTape(Band(lengthOfTape(pattern, color), along, size.height * BROAD))
        }
    }
}

/** A pattern to choose, drawn as a piece of the tape it makes. */
@Composable
internal fun PatternSwatch(pattern: TapePattern, inUse: Boolean, onChoose: () -> Unit) {
    val frame = if (inUse) MaterialTheme.colorScheme.onSurface else Color.Transparent
    Canvas(
        Modifier
            .size(SWATCH_WIDTH.dp, SWATCH_HEIGHT.dp)
            .border(2.dp, frame, RoundedCornerShape(4.dp))
            .padding(3.dp)
            .clickable(onClick = onChoose)
            .testTag(AnnotateTags.pattern(pattern))
            .semantics { selected = inUse },
    ) {
        val along = listOf(Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
        drawTape(Band(lengthOfTape(pattern, InkColor(pattern.ground)), along, size.height))
    }
}

/** A tape of this pattern, or of this colour when it has none; where it lies does not matter for a sample. */
private fun lengthOfTape(pattern: TapePattern?, color: InkColor): Stroke {
    val ground = pattern?.let { InkColor(it.ground) } ?: color
    return Stroke(listOf(PagePoint(0f, 0f), PagePoint(1f, 0f)), ground, 1f, PenKind.TAPE, pattern = pattern)
}

private const val SAMPLE_HEIGHT = 64
private const val SWATCH_WIDTH = 84
private const val SWATCH_HEIGHT = 34
private const val FROM = 0.25f
private const val TO = 0.75f
private const val BROAD = 0.4f
