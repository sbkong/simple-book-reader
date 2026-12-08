package com.irochi.simplebookreader.app.common

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable

/** One tab of the side panel: its name and what it shows. */
class PanelTab(@StringRes val label: Int, val content: @Composable () -> Unit)
