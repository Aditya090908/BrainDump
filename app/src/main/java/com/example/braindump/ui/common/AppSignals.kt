package com.example.braindump.ui.common

import kotlinx.coroutines.flow.MutableStateFlow

/** Tiny process-wide signals so screens can refresh when the app returns to the foreground. */
object AppSignals {
    val foreground = MutableStateFlow(false)
    /** Incremented every time MainActivity resumes (for example after the user visits Settings). */
    val resumed = MutableStateFlow(0)
}
