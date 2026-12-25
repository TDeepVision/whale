package com.whale.app.core.update

import android.os.Build
import android.util.Log
import com.whale.app.BuildConfig
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.di.IoDispatcher
import com.whale.app.domain.model.AppSettings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Asks GitHub for the latest whale release. It only reports; the user downloads and installs. */
@Singleton
class AppUpdateChecker @Inject constructor(
    private val http: dagger.Lazy<OkHttpClient>,
    private val settings: SettingsRepository,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    /** The quiet check at app start: only when auto-update is on and a day has passed. Failures are only logged. */
    suspend fun checkIfDue(nowMillis: Long = System.currentTimeMillis()): AppUpdate? {
        val app = settings.currentAppSettings()
        // A clock that was set back must not stop the checks.
        val waiting = nowMillis - app.appLastUpdateCheckMillis in 0 until AppSettings.DAY_MILLIS
        if (!app.appAutoUpdate || waiting) return null
        return check(nowMillis).onFailure { Log.w(TAG, "Quiet update check failed", it) }.getOrNull()
    }

    /** The newer release, or `null` when this is the latest. */
    suspend fun check(
        nowMillis: Long = System.currentTimeMillis(),
        current: String = BuildConfig.VERSION_NAME.removeSuffix("-debug"),
        abis: List<String> = Build.SUPPORTED_ABIS.orEmpty().toList(),
    ): Result<AppUpdate?> = try {
        val (code, body) = fetchLatest()
        // Any answer counts, also a refusal, so GitHub is asked once a day; without a network the next start tries again.
        settings.updateAppSettings { it.copy(appLastUpdateCheckMillis = nowMillis) }
        if (code != HTTP_OK) throw IOException("GitHub answered $code")
        Result.success(AppRelease.parse(body).asUpdateOf(current, abis))
    } catch (e: IOException) {
        Result.failure(e)
    } catch (e: IllegalArgumentException) {
        Result.failure(e)
    }

    private suspend fun fetchLatest(): Pair<Int, String> = runInterruptible(io) {
        val request = Request.Builder()
            .url(LATEST_URL)
            // GitHub refuses requests without a user agent (403).
            .header("User-Agent", "Whale-Android/${BuildConfig.VERSION_NAME}")
            .header("Accept", "application/vnd.github+json")
            .build()
        http.get().newCall(request).execute().use { it.code to it.body.string() }
    }

    companion object {
        private const val TAG = "AppUpdateChecker"
        private const val HTTP_OK = 200
        const val LATEST_URL = "https://api.github.com/repos/TDeepVision/whale/releases/latest"
    }
}
