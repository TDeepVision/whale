package com.whale.app.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.whale.app.ui.feature.download.DownloadScreen
import com.whale.app.ui.feature.download.FormatPage
import com.whale.app.ui.feature.downloads.DownloadsScreen
import com.whale.app.ui.feature.queue.QueueScreen
import com.whale.app.ui.feature.settings.SettingsCategory
import com.whale.app.ui.feature.settings.SettingsRootPage
import com.whale.app.ui.feature.settings.pages.AboutPage
import com.whale.app.ui.feature.settings.pages.AppearancePage
import com.whale.app.ui.feature.settings.pages.CommandTemplatesPage
import com.whale.app.ui.feature.settings.pages.CookieWebViewPage
import com.whale.app.ui.feature.settings.pages.CookiesPage
import com.whale.app.ui.feature.settings.pages.CreditsPage
import com.whale.app.ui.feature.settings.pages.DarkThemePage
import com.whale.app.ui.feature.settings.pages.DirectoryPage
import com.whale.app.ui.feature.settings.pages.FormatSettingsPage
import com.whale.app.ui.feature.settings.pages.GeneralPage
import com.whale.app.ui.feature.settings.pages.InteractionPage
import com.whale.app.ui.feature.settings.pages.LanguagesPage
import com.whale.app.ui.feature.settings.pages.NetworkPage
import com.whale.app.ui.feature.settings.pages.SubtitlePage
import com.whale.app.ui.feature.settings.pages.TemplateEditPage
import com.whale.app.ui.navigation.CookieWebViewRoute
import com.whale.app.ui.navigation.CookiesRoute
import com.whale.app.ui.navigation.CreditsRoute
import com.whale.app.ui.navigation.DarkThemeRoute
import com.whale.app.ui.navigation.DownloadRoute
import com.whale.app.ui.navigation.DownloadsRoute
import com.whale.app.ui.navigation.FormatRoute
import com.whale.app.ui.navigation.LanguagesRoute
import com.whale.app.ui.navigation.QueueRoute
import com.whale.app.ui.navigation.SettingsCategoryRoute
import com.whale.app.ui.navigation.SettingsRoute
import com.whale.app.ui.navigation.SubtitleSettingsRoute
import com.whale.app.ui.navigation.TemplateEditRoute
import com.whale.app.ui.theme.motion.animatedComposable
import com.whale.app.ui.theme.motion.pagePopEnter
import com.whale.app.ui.theme.motion.pagePopExit

@Composable
fun WhaleRoot(sharedUrl: String? = null, onSharedUrlConsumed: () -> Unit = {}) {
    val navController = rememberNavController()
    // Pages enter from the reading end: from the right in LTR, from the left in RTL.
    val direction = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    LaunchedEffect(sharedUrl) {
        // A shared link always lands on Home, without stacking a second Home.
        if (sharedUrl != null) navController.popBackStack<DownloadRoute>(inclusive = false)
    }
    // Only the settled page may go back, so a double tap mid-transition cannot pop Home and leave a blank screen.
    val back: () -> Unit = {
        if (navController.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED) navController.popBackStack()
    }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        NavHost(
            navController = navController,
            startDestination = DownloadRoute,
            modifier = Modifier.fillMaxSize(),
            // The back gesture runs the same motion as the back arrow (the library default would shrink the page to 0.7).
            predictivePopEnterTransition = { _ -> pagePopEnter(direction) },
            predictivePopExitTransition = { _ -> pagePopExit(direction) },
        ) {
            animatedComposable<DownloadRoute>(direction) {
                DownloadScreen(
                    sharedUrl = sharedUrl,
                    onSharedUrlConsumed = onSharedUrlConsumed,
                    onOpenSettings = { navController.navigate(SettingsRoute) { launchSingleTop = true } },
                    onOpenQueue = { navController.navigate(QueueRoute) { launchSingleTop = true } },
                    onOpenDownloads = { navController.navigate(DownloadsRoute) { launchSingleTop = true } },
                    onOpenFormats = { navController.navigate(FormatRoute) { launchSingleTop = true } },
                )
            }
            animatedComposable<FormatRoute>(direction) { entry ->
                // The page edits the same download as Home, so it uses Home's ViewModel.
                val home = remember(entry) { navController.getBackStackEntry<DownloadRoute>() }
                // Pops only this page, even mid-transition, so a quick close never leaves it open and empty.
                FormatPage(viewModel = hiltViewModel(home), onClose = { navController.popBackStack<FormatRoute>(inclusive = true) })
            }
            animatedComposable<QueueRoute>(direction) { QueueScreen(onNavigateBack = back) }
            animatedComposable<DownloadsRoute>(direction) { DownloadsScreen(onNavigateBack = back) }
            animatedComposable<SettingsRoute>(direction) {
                SettingsRootPage(
                    onNavigateBack = back,
                    onOpenCategory = { navController.navigate(SettingsCategoryRoute(it.name)) { launchSingleTop = true } },
                )
            }
            animatedComposable<SettingsCategoryRoute>(direction) { entry ->
                val category = SettingsCategory.valueOf(entry.toRoute<SettingsCategoryRoute>().name)
                when (category) {
                    SettingsCategory.General -> GeneralPage(onNavigateBack = back)
                    SettingsCategory.Directory -> DirectoryPage(onNavigateBack = back)
                    SettingsCategory.Format -> FormatSettingsPage(
                        onNavigateBack = back,
                        onOpenSubtitles = { navController.navigate(SubtitleSettingsRoute) { launchSingleTop = true } },
                    )
                    SettingsCategory.Network -> NetworkPage(
                        onNavigateBack = back,
                        onOpenCookies = { navController.navigate(CookiesRoute) { launchSingleTop = true } },
                    )
                    SettingsCategory.Interaction -> InteractionPage(onNavigateBack = back)
                    SettingsCategory.Commands -> CommandTemplatesPage(
                        onNavigateBack = back,
                        onEditTemplate = { id ->
                            navController.navigate(TemplateEditRoute(id)) { launchSingleTop = true }
                        },
                    )
                    SettingsCategory.Appearance ->
                        AppearancePage(
                            onNavigateBack = back,
                            onOpenDarkTheme = {
                                navController.navigate(DarkThemeRoute) { launchSingleTop = true }
                            },
                            onOpenLanguages = {
                                navController.navigate(LanguagesRoute) { launchSingleTop = true }
                            },
                        )
                    SettingsCategory.About ->
                        AboutPage(
                            onNavigateBack = back,
                            onOpenCredits = {
                                navController.navigate(CreditsRoute) { launchSingleTop = true }
                            },
                        )
                }
            }
            animatedComposable<TemplateEditRoute>(direction) { entry ->
                TemplateEditPage(
                    templateId = entry.toRoute<TemplateEditRoute>().id,
                    onDismissRequest = back,
                )
            }
            animatedComposable<CreditsRoute>(direction) { CreditsPage(onNavigateBack = back) }
            animatedComposable<SubtitleSettingsRoute>(direction) { SubtitlePage(onNavigateBack = back) }
            animatedComposable<DarkThemeRoute>(direction) { DarkThemePage(onNavigateBack = back) }
            animatedComposable<LanguagesRoute>(direction) { LanguagesPage(onNavigateBack = back) }
            animatedComposable<CookiesRoute>(direction) {
                CookiesPage(
                    onNavigateBack = back,
                    onOpenWebView = { url ->
                        navController.navigate(CookieWebViewRoute(url)) { launchSingleTop = true }
                    },
                )
            }
            animatedComposable<CookieWebViewRoute>(direction) { entry ->
                CookieWebViewPage(
                    url = entry.toRoute<CookieWebViewRoute>().url,
                    onNavigateBack = back,
                )
            }
        }
    }
}
