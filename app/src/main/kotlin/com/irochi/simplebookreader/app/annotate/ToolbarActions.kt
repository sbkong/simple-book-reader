package com.irochi.simplebookreader.app.annotate

/** Turning pages and finishing, which the reader does from the toolbar while a tool has the finger. */
class ToolbarActions(val onPrevious: () -> Unit, val onNext: () -> Unit, val onDone: () -> Unit)
