package com.irochi.simplebookreader.engine.epub

import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.fragment.app.FragmentActivity

/** An empty screen with one container for the reader to live in during tests. */
class EpubTestActivity : FragmentActivity() {
    val containerId: Int = View.generateViewId()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { id = containerId })
    }
}
