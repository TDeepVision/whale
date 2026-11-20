package com.whale.app.ui.theme.motion

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

@PublishedApi internal const val OFFSET = 0.10f

/** A destination with Seal's page transitions; [direction] is 1 for LTR and -1 for RTL so pages enter from the reading end. */
inline fun <reified T : Any> NavGraphBuilder.animatedComposable(
    direction: Int,
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T>(
        enterTransition = {
            materialSharedAxisXIn(initialOffsetX = { (it * OFFSET).toInt() * direction })
        },
        exitTransition = {
            materialSharedAxisXOut(targetOffsetX = { -(it * OFFSET).toInt() * direction })
        },
        popEnterTransition = {
            materialSharedAxisXIn(initialOffsetX = { -(it * OFFSET).toInt() * direction })
        },
        popExitTransition = {
            materialSharedAxisXOut(targetOffsetX = { (it * OFFSET).toInt() * direction })
        },
        // An opaque page, so the page underneath never shows through during a transition or back gesture.
        content = { entry ->
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content(entry) }
        },
    )
}
