package com.irochi.simplebookreader.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.irochi.simplebookreader.app.common.LocalQuickChoice
import com.irochi.simplebookreader.app.common.QuickChoice
import com.irochi.simplebookreader.domain.reading.QuickSettingsKept
import kotlinx.coroutines.launch

/**
 * Lets everything in [content] show the menu of quick settings as the reader made it, and change
 * it as the app's settings do. The menu is as it comes for the moment it takes to read the choice.
 */
@Composable
internal fun WithQuickChoice(kept: QuickSettingsKept, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val now by remember(kept) { kept.quick() }.collectAsState(initial = null)
    val choice = now?.let { menu ->
        QuickChoice(menu) { item, taken -> scope.launch { kept.save(menu.with(item, taken)) } }
    }
    CompositionLocalProvider(LocalQuickChoice provides choice, content = content)
}
