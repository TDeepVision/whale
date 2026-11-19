package com.whale.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.whale.rust.DownloadEngine
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RustEngineSmokeTest {
    @Test
    fun engineLoadsAndHasNoSavedTasks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.cacheDir, "rust-smoke-${System.nanoTime()}")
        val engine = DownloadEngine(dir.path, "whale/${BuildConfig.VERSION_NAME}")
        try {
            assertTrue(engine.listResumable().isEmpty())
        } finally {
            engine.close()
            dir.deleteRecursively()
        }
    }
}
