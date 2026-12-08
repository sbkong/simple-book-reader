package com.irochi.simplebookreader.app

import android.app.Application
import android.content.Context
import androidx.test.runner.AndroidJUnitRunner
import dagger.hilt.android.testing.HiltTestApplication

/** Starts the app as Hilt's test application, so each test can bring storage that is forgotten afterwards. */
class HiltTestRunner : AndroidJUnitRunner() {
    override fun newApplication(loader: ClassLoader?, name: String?, context: Context?): Application =
        super.newApplication(loader, HiltTestApplication::class.java.name, context)
}
