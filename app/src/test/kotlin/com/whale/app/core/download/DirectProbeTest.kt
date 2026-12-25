package com.whale.app.core.download

import com.whale.app.domain.model.DownloadSettings
import com.whale.rust.EngineException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DirectProbeTest {

    private val url = "https://e.com/a.zip"
    private val settings = DownloadSettings()

    @Test
    fun `a direct file is reported with its name and size`() = runTest {
        val engine = FakeEngine().apply { probeResult = Result.success(direct("a.zip", 100uL)) }
        val probe = DirectProbe(dagger.Lazy { engine }, this, StandardTestDispatcher(testScheduler))

        assertEquals(DirectInfo("a.zip", 100L), probe.probe(url, settings))
    }

    @Test
    fun `web pages and failures are not direct`() = runTest {
        val engine = FakeEngine()
        val probe = DirectProbe(dagger.Lazy { engine }, this, StandardTestDispatcher(testScheduler))

        assertNull(probe.probe(url, settings))

        engine.probeResult = Result.failure(EngineException.Network("x"))
        assertNull(probe.probe("https://e.com/b", settings))
    }

    @Test
    fun `results are cached but failures are retried`() = runTest {
        val engine = FakeEngine().apply { probeResult = Result.success(direct()) }
        val probe = DirectProbe(dagger.Lazy { engine }, this, StandardTestDispatcher(testScheduler))

        probe.probe(url, settings)
        probe.probe(url, settings)
        assertEquals(1, engine.probeCount)

        engine.probeResult = Result.failure(EngineException.Network("x"))
        probe.probe("https://e.com/b", settings)
        probe.probe("https://e.com/b", settings)
        assertEquals(3, engine.probeCount)
    }

    @Test
    fun `a slow probe times out but keeps running for the next caller`() = runTest {
        val engine = FakeEngine().apply {
            probeResult = Result.success(direct())
            probeDelayMillis = 6_000
        }
        val probe = DirectProbe(dagger.Lazy { engine }, this, StandardTestDispatcher(testScheduler))

        assertNull(probe.probe(url, settings))

        advanceTimeBy(2_000)
        assertEquals(DirectInfo("file.zip", 100L), probe.probe(url, settings))
        assertEquals(1, engine.probeCount)
    }

    @Test
    fun `proxy settings skip the probe`() = runTest {
        val engine = FakeEngine()
        val probe = DirectProbe(dagger.Lazy { engine }, this, StandardTestDispatcher(testScheduler))

        assertNull(probe.probe(url, DownloadSettings(useProxy = true)))
        assertEquals(0, engine.probeCount)
    }

    @Test
    fun `a speed limit skips the engine, which has none`() = runTest {
        val engine = FakeEngine().apply { probeResult = Result.success(direct()) }
        val probe = DirectProbe(dagger.Lazy { engine }, this, StandardTestDispatcher(testScheduler))

        assertNull(probe.probe(url, settings.copy(rateLimit = true)))
        assertEquals(0, engine.probeCount)
    }
}
