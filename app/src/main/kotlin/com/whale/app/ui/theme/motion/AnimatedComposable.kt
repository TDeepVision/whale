package com.whale.app.ui.theme.motion

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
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
@PublishedApi internal const val ENTER_OFFSET = 0.15f
private const val SCALE_DURATION = 350
private const val SCALE = 0.9f

/** The page underneath, coming back: slides in and grows from 0.9. Used by the back arrow and the back gesture alike. */
fun pagePopEnter(direction: Int): EnterTransition =
    scaleIn(animationSpec = tween(SCALE_DURATION, easing = EmphasizedDecelerate), initialScale = SCALE) +
        materialSharedAxisXIn(initialOffsetX = { -(it * OFFSET).toInt() * direction })

/** The page being closed: slides out and shrinks to 0.9. Used by the back arrow and the back gesture alike. */
fun pagePopExit(direction: Int): ExitTransition =
    materialSharedAxisXOut(targetOffsetX = { (it * OFFSET).toInt() * direction }) +
        scaleOut(targetScale = SCALE, animationSpec = tween(SCALE_DURATION, easing = EmphasizedAccelerate))

/** A destination with Seal's page transitions; [direction] is 1 for LTR and -1 for RTL so pages enter from the reading end. */
inline fun <reified T : Any> NavGraphBuilder.animatedComposable(
    direction: Int,
    noinline content: @Composable AnimatedContentScope.(NavBackStackEntry) -> Unit,
) {
    composable<T>(
        enterTransition = { materialSharedAxisXIn(initialOffsetX = { (it * ENTER_OFFSET).toInt() * direction }) },
        exitTransition = { materialSharedAxisXOut(targetOffsetX = { -(it * OFFSET).toInt() * direction }) },
        popEnterTransition = { pagePopEnter(direction) },
        popExitTransition = { pagePopExit(direction) },
        // An opaque page, so the page underneath never shows through during a transition or back gesture.
        content = { entry ->
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content(entry) }
        },
    )
}
