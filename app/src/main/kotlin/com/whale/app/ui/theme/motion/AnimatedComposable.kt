package com.whale.app.ui.theme.motion

import android.os.Build
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable

val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 1f, 1f)

@PublishedApi internal const val OFFSET = 0.10f
@PublishedApi internal const val PREDICTIVE_ENTER_OFFSET = 0.15f
@PublishedApi internal const val SCALE_DURATION = 350
@PublishedApi internal const val SCALE = 0.9f

/** A destination with Seal's page transitions; [direction] is 1 for LTR and -1 for RTL so pages enter from the reading end. */
inline fun <reified T : Any> NavGraphBuilder.animatedComposable(
    direction: Int,
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    val predictiveBack = Build.VERSION.SDK_INT >= 34
    composable<T>(
        enterTransition = {
            materialSharedAxisXIn(
                initialOffsetX = {
                    (it * if (predictiveBack) PREDICTIVE_ENTER_OFFSET else OFFSET).toInt() * direction
                },
            )
        },
        exitTransition = {
            materialSharedAxisXOut(targetOffsetX = { -(it * OFFSET).toInt() * direction })
        },
        popEnterTransition = {
            if (predictiveBack) {
                scaleIn(
                    animationSpec = tween(SCALE_DURATION, easing = EmphasizedDecelerate),
                    initialScale = SCALE,
                ) + materialSharedAxisXIn(
                    initialOffsetX = { -(it * OFFSET).toInt() * direction },
                )
            } else {
                materialSharedAxisXIn(initialOffsetX = { -(it * OFFSET).toInt() * direction })
            }
        },
        popExitTransition = {
            if (predictiveBack) {
                materialSharedAxisXOut(targetOffsetX = { (it * OFFSET).toInt() * direction }) + scaleOut(
                    targetScale = SCALE,
                    animationSpec = tween(SCALE_DURATION, easing = EmphasizedAccelerate),
                )
            } else {
                materialSharedAxisXOut(targetOffsetX = { (it * OFFSET).toInt() * direction })
            }
        },
        // An opaque page, so the page underneath never shows through during a transition or back gesture.
        content = { entry ->
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content(entry) }
        },
    )
}
