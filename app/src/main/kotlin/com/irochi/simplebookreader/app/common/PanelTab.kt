package com.irochi.simplebookreader.app.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector

/** One tab of the side panel: its name, the picture it is known by where tabs are pictures, and what it shows. */
class PanelTab(@StringRes val label: Int, val icon: ImageVector, val content: @Composable () -> Unit)
