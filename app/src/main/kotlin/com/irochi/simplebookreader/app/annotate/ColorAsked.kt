package com.irochi.simplebookreader.app.annotate

import com.irochi.simplebookreader.domain.annotation.InkColor

/** A colour being asked for: the one to start from, the ones picked lately, and who is told the answer. */
class ColorAsked(val from: InkColor, val recent: List<InkColor>, val onPicked: (InkColor) -> Unit)
