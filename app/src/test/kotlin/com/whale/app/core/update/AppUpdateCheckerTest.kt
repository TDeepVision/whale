package com.whale.app.core.update

import com.whale.app.BuildConfig
import com.whale.app.domain.model.AppSettings.Companion.DAY_MILLIS
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {
    private val now = 1_800_000_000_000L

    private fun check(autoUpdate: Boolean = true, block: suspend TestScope.(FakeReleases) -> Unit) = runTest {
        val releases = FakeReleases(backgroundScope, StandardTestDispatcher(testScheduler))
        releases.settings.updateAppSettings { it.copy(appAutoUpdate = autoUpdate) }
        block(releases)
    }

    @Test
    fun `the request names the app and asks for GitHub's format`() = check { releases ->
        releases.checker.check(now)

        val request = releases.requests.single()
        assertEquals("https://api.github.com/repos/TDeepVision/whale/releases/latest", request.url.toString())
        assertEquals("Whale-Android/${BuildConfig.VERSION_NAME}", request.header("User-Agent"))
        assertEquals("application/vnd.github+json", request.header("Accept"))
    }

    @Test
    fun `nothing is asked while auto-update is off`() = check(autoUpdate = false) { releases ->
        assertNull(releases.checker.checkIfDue(now))
        assertEquals(0, releases.requests.size)
    }

    @Test
    fun `the quiet check runs once a day`() = check { releases ->
        assertEquals("99.0.0", releases.checker.checkIfDue(now)?.version)
        assertNull(releases.checker.checkIfDue(now + DAY_MILLIS - 1))
        assertEquals(1, releases.requests.size)

        assertEquals("99.0.0", releases.checker.checkIfDue(now + DAY_MILLIS)?.version)
        assertEquals(now + DAY_MILLIS, releases.settings.currentAppSettings().appLastUpdateCheckMillis)
    }

    @Test
    fun `a clock that was set back does not stop the checks`() = check { releases ->
        releases.checker.checkIfDue(now)
        releases.checker.checkIfDue(now - DAY_MILLIS)

        assertEquals(2, releases.requests.size)
    }

    @Test
    fun `without a network the quiet check says nothing and the next start tries again`() = check { releases ->
        val answer = releases.body
        releases.body = null
        assertNull(releases.checker.checkIfDue(now))
        assertEquals(0L, releases.settings.currentAppSettings().appLastUpdateCheckMillis)

        releases.body = answer
        assertEquals("99.0.0", releases.checker.checkIfDue(now + 1)?.version)
    }

    @Test
    fun `a refusal is a failure and waits for the next day`() = check { releases ->
        releases.code = 403
        assertTrue(releases.checker.check(now).isFailure)
        assertNull(releases.checker.checkIfDue(now + 1))
        assertEquals(1, releases.requests.size)
    }

    @Test
    fun `an unreadable answer is a failure`() = check { releases ->
        releases.body = "<html>"
        assertTrue(releases.checker.check(now).isFailure)
    }

    @Test
    fun `the installed version is the latest`() = check { releases ->
        releases.body = FakeReleases.releaseJson("v1.0.0")
        assertEquals(Result.success(null), releases.checker.check(now, current = "1.0.0", abis = emptyList()))
    }
}
