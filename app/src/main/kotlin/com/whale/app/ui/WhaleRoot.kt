package com.whale.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.whale.app.ui.components.LocalBottomBarHidden
import com.whale.app.ui.components.PillNavBar
import com.whale.app.ui.feature.download.DownloadScreen
import com.whale.app.ui.feature.downloads.DownloadsScreen
import com.whale.app.ui.feature.settings.SettingsScreen
import com.whale.app.ui.navigation.DownloadRoute
import com.whale.app.ui.navigation.DownloadsRoute
import com.whale.app.ui.navigation.SettingsRoute
import com.whale.app.ui.navigation.TopLevelDestination

@Composable
fun WhaleRoot(sharedUrl: String? = null, onSharedUrlConsumed: () -> Unit = {}) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    LaunchedEffect(sharedUrl) {
        if (sharedUrl != null && currentDestination?.hasRoute(DownloadRoute::class) != true) {
            navController.navigate(DownloadRoute) { launchSingleTop = true }
        }
    }
    val bottomBarHidden = remember { mutableStateOf(false) }
    val selected = TopLevelDestination.entries.firstOrNull { top ->
        currentDestination?.hasRoute(top.route::class) == true
    }

    CompositionLocalProvider(LocalBottomBarHidden provides bottomBarHidden) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = DownloadRoute,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    composable<DownloadRoute> { DownloadScreen(sharedUrl = sharedUrl, onSharedUrlConsumed = onSharedUrlConsumed) }
                    composable<DownloadsRoute> { DownloadsScreen() }
                    composable<SettingsRoute> { SettingsScreen() }
                }

                // Slides away while a screen shows its own bar (multi-selection).
                AnimatedVisibility(
                    visible = selected != null && !bottomBarHidden.value,
                    enter = slideInVertically { it } + fadeIn(),
                    exit = slideOutVertically { it } + fadeOut(),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    PillNavBar(
                        destinations = TopLevelDestination.entries,
                        selected = selected,
                        onSelect = { destination ->
                            navController.navigate(destination.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        modifier = Modifier
                            .navigationBarsPadding()
                            .padding(bottom = 12.dp),
                    )
                }
            }
        }
    }
}
