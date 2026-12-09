package com.irochi.simplebookreader.app.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * A star drawn as an outline, for a place that is not bookmarked. The small set of icons the app
 * ships has only the filled star, so the outline is drawn here from the usual Material shape.
 */
internal val StarOutline: ImageVector by lazy {
    ImageVector.Builder("StarOutline", SIZE.dp, SIZE.dp, SIZE, SIZE)
        .addPath(PathParser().parsePathString(OUTLINE).toNodes(), fill = SolidColor(Color.Black))
        .build()
}

private const val SIZE = 24f
private const val OUTLINE = "M22,9.24l-7.19,-0.62L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21 12,17.27 18.18,21" +
    "l-1.63,-7.03L22,9.24zM12,15.4l-3.76,2.27 1,-4.28 -3.32,-2.88 4.38,-0.38L12,6.1l1.71,4.04 4.38,0.38" +
    " -3.32,2.88 1,4.28L12,15.4z"
