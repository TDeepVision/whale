package com.whale.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.whale.app.data.settings.SettingsRepository
import com.whale.app.domain.model.DarkThemeMode
import com.whale.app.ui.WhaleRoot
import com.whale.app.ui.theme.WhaleTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var settings: SettingsRepository

    /** A link shared from another app, waiting to be put into the URL field. */
    private var sharedUrl by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Hold the splash until the stored settings are known, so the first frame never shows defaults.
        installSplashScreen().setKeepOnScreenCondition { settings.stored.value == null }
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) sharedUrl = extractSharedUrl(intent)
        setContent {
            val stored by settings.stored.collectAsStateWithLifecycle()
            val t = stored?.app ?: return@setContent
            val dark = when (t.darkTheme) {
                DarkThemeMode.FollowSystem -> isSystemInDarkTheme()
                DarkThemeMode.Light -> false
                DarkThemeMode.Dark -> true
            }
            // Keep status and navigation bar icons readable when the app theme differs from the system's.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                onDispose {}
            }
            WhaleTheme(
                darkTheme = dark,
                seedColor = t.seedColor,
                paletteStyleIndex = t.paletteStyleIndex,
                dynamicColor = t.dynamicColor,
                highContrast = t.highContrast,
            ) {
                WhaleRoot(sharedUrl = sharedUrl, onSharedUrlConsumed = { sharedUrl = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        extractSharedUrl(intent)?.let { sharedUrl = it }
    }

    private fun extractSharedUrl(intent: Intent?): String? {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("text/") != true) return null
        val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return null
        return URL_REGEX.find(text)?.value
    }

    private companion object {
        val URL_REGEX = Regex("https?://\\S+", RegexOption.IGNORE_CASE)
    }
}

