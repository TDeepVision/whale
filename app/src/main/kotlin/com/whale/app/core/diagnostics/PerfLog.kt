package com.whale.app.core.diagnostics

import android.util.Log
import com.whale.app.BuildConfig

/** Debug-only timing logs (tag "WhalePerf"). They compile to nothing useful in release builds. */
object PerfLog {
    private const val TAG = "WhalePerf"
    private const val MAX_LINE = 160

    fun now(): Long = System.nanoTime() / 1_000_000

    fun log(message: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, message)
    }

    /** Logs "label: N ms" measured from [startMillis]. */
    fun since(label: String, startMillis: Long) {
        if (BuildConfig.DEBUG) Log.d(TAG, "$label: ${now() - startMillis} ms")
    }

    fun line(label: String, startMillis: Long, text: String) {
        if (BuildConfig.DEBUG) Log.d(TAG, "+${now() - startMillis}ms [$label] ${text.take(MAX_LINE)}")
    }
}


